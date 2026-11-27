package com.ruoyi.system.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;

/**
 * 视频能力服务：ZLMediaKit API + FFmpeg 截图
 *
 * 所有方法都不抛异常，失败返回 null / false，由调用方决定怎么处理。
 *
 * 实测结论（2026-11-24）：
 * - ZLM 的 getSnap 在本版本（git eeb2693）上不可用：带上参数一律返回 404，
 *   所以截图改走 FFmpeg，实测 70ms 出一张 286KB 的 jpg，更稳。
 * - addStreamProxy 的 rtp_type=0 可用，返回的 key 形如 __defaultVhost__/live/{stream}。
 *
 * @author exam
 */
@Service
public class ZlmService
{
    private static final Logger log = LoggerFactory.getLogger(ZlmService.class);

    private static final String VHOST = "__defaultVhost__";

    private static final String APP = "live";

    @Value("${zlm.api-base}")
    private String apiBase;

    @Value("${zlm.secret}")
    private String secret;

    @Value("${ffmpeg.path}")
    private String ffmpegPath;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    // ==================== 录制控制 ====================

    /** 开始录制 MP4，成功返回 true */
    public boolean startRecord(String streamId)
    {
        JSONObject result = call("startRecord", params(
                "type", "1", "vhost", VHOST, "app", APP, "stream", streamId));
        boolean ok = result != null && result.getIntValue("code") == 0 && result.getBooleanValue("result");
        if (!ok)
        {
            log.warn("startRecord 失败，stream={}，返回={}", streamId, result);
        }
        return ok;
    }

    /** 停止录制，成功返回 true */
    public boolean stopRecord(String streamId)
    {
        JSONObject result = call("stopRecord", params(
                "type", "1", "vhost", VHOST, "app", APP, "stream", streamId));
        boolean ok = result != null && result.getIntValue("code") == 0 && result.getBooleanValue("result");
        if (!ok)
        {
            log.warn("stopRecord 失败，stream={}，返回={}", streamId, result);
        }
        return ok;
    }

    /** 是否正在录制 */
    public boolean isRecording(String streamId)
    {
        JSONObject result = call("isRecording", params(
                "type", "1", "vhost", VHOST, "app", APP, "stream", streamId));
        return result != null && result.getIntValue("code") == 0 && result.getBooleanValue("status");
    }

    // ==================== 流与代理 ====================

    /**
     * 在线流的集合：getMediaList 同一个流会返回多条（rtsp/rtmp/hls/...），
     * 这里只取 schema=rtsp 的那条，用它判断设备是否在线。
     *
     * 返回值区分两种情况：
     * - 返回 null：ZLM 调不通（服务没起 / 网络问题），调用方应跳过本轮检测
     * - 返回空集合：ZLM 正常，但当前没有任何流
     *
     * 不区分这两者会把"ZLM 挂了"误判成"所有摄像头离线"，进而刷出一堆告警。
     */
    public Set<String> getOnlineStreams()
    {
        JSONObject result = call("getMediaList", params("vhost", VHOST, "app", APP));
        if (result == null || result.getIntValue("code") != 0)
        {
            return null;
        }
        Set<String> streams = new HashSet<>();
        JSONArray data = result.getJSONArray("data");
        if (data == null)
        {
            return streams;
        }
        for (int i = 0; i < data.size(); i++)
        {
            JSONObject item = data.getJSONObject(i);
            if ("rtsp".equals(item.getString("schema")))
            {
                streams.add(item.getString("stream"));
            }
        }
        return streams;
    }

    /** 让 ZLM 去拉一路 RTSP，成功返回 proxyKey（删除代理时要用它） */
    public String addStreamProxy(String streamId, String rtspUrl)
    {
        JSONObject result = call("addStreamProxy", params(
                "vhost", VHOST,
                "app", APP,
                "stream", streamId,
                "url", rtspUrl,
                "enable_rtsp", "1",
                "enable_rtmp", "1",
                "enable_hls", "0",
                "enable_mp4", "0",
                "rtp_type", "0"));
        if (result != null && result.getIntValue("code") == 0)
        {
            JSONObject data = result.getJSONObject("data");
            return data == null ? null : data.getString("key");
        }
        log.warn("addStreamProxy 失败，stream={}，url={}，返回={}", streamId, rtspUrl, result);
        return null;
    }

    /** 删除拉流代理 */
    public boolean delStreamProxy(String proxyKey)
    {
        JSONObject result = call("delStreamProxy", params("key", proxyKey));
        return result != null && result.getIntValue("code") == 0;
    }

    /** 强制关闭某路流 */
    public boolean closeStreams(String streamId)
    {
        JSONObject result = call("close_streams", params(
                "vhost", VHOST, "app", APP, "stream", streamId, "force", "1"));
        return result != null && result.getIntValue("code") == 0;
    }

    // ==================== 截图（FFmpeg） ====================

    /** 对在线流截一帧 */
    public byte[] snapshotFromRtsp(String rtspUrl)
    {
        return runFfmpeg(List.of("-rtsp_transport", "tcp", "-i", rtspUrl, "-frames:v", "1", "-q:v", "2"));
    }

    /** 从已封口的 MP4 抽一帧（取第 1 秒，避免首帧黑屏） */
    public byte[] snapshotFromFile(String mp4Path)
    {
        return runFfmpeg(List.of("-ss", "1", "-i", mp4Path, "-frames:v", "1", "-q:v", "2"));
    }

    private byte[] runFfmpeg(List<String> inputArgs)
    {
        Path tempFile = null;
        try
        {
            tempFile = Files.createTempFile("snapshot", ".jpg");
            List<String> command = new ArrayList<>();
            command.add(ffmpegPath);
            command.add("-y");
            command.add("-loglevel");
            command.add("error");
            command.addAll(inputArgs);
            command.add(tempFile.toString());

            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            if (!process.waitFor(15, TimeUnit.SECONDS))
            {
                process.destroyForcibly();
                log.warn("ffmpeg 截图超时");
                return null;
            }
            byte[] bytes = Files.readAllBytes(tempFile);
            return bytes.length > 0 ? bytes : null;
        }
        catch (Exception e)
        {
            log.warn("ffmpeg 截图失败：{}", e.getMessage());
            return null;
        }
        finally
        {
            if (tempFile != null)
            {
                try
                {
                    Files.deleteIfExists(tempFile);
                }
                catch (IOException ignored)
                {
                    // 临时文件删不掉不影响主流程
                }
            }
        }
    }

    // ==================== 内部工具 ====================

    private JSONObject call(String api, Map<String, String> params)
    {
        try
        {
            StringBuilder url = new StringBuilder(apiBase)
                    .append("/").append(api)
                    .append("?secret=").append(secret);
            for (Map.Entry<String, String> entry : params.entrySet())
            {
                url.append("&").append(entry.getKey()).append("=")
                        .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(url.toString()))
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200)
            {
                log.warn("ZLM {} 返回 HTTP {}", api, response.statusCode());
                return null;
            }
            return JSON.parseObject(response.body());
        }
        catch (Exception e)
        {
            log.warn("ZLM {} 调用失败：{}", api, e.getMessage());
            return null;
        }
    }

    /** 按顺序拼参数，Map.of 有键值对上限，这里更自由 */
    private Map<String, String> params(String... keyValues)
    {
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2)
        {
            map.put(keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
