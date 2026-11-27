package com.ruoyi.web.controller.exam;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.RecordSession;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.IRecordSessionService;
import com.ruoyi.system.service.ZlmService;

/**
 * 设备（摄像头）管理
 *
 * 本类只做数据库读写。调 addStreamProxy / delStreamProxy 的代码放在 ZlmService 里，
 * 等 ZLMediaKit 启动并实测通过后再接进来。
 *
 * @author exam
 */
@RestController
@RequestMapping("/camera")
public class CameraController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(CameraController.class);

    @Autowired
    private ICameraService cameraService;

    @Autowired
    private IRecordSessionService recordSessionService;

    @Autowired
    private ZlmService zlmService;

    /** 播放地址的 host 与 port 来自配置，不写死在代码里 */
    @Value("${zlm.http-host}")
    private String zlmHttpHost;

    @Value("${zlm.http-port}")
    private String zlmHttpPort;

    /** 列表（可按考场、在线状态过滤，按设备名搜索） */
    @PreAuthorize("@ss.hasPermi('camera:list')")
    @GetMapping("/list")
    public TableDataInfo list(Camera camera)
    {
        startPage();
        LambdaQueryWrapper<Camera> qw = new LambdaQueryWrapper<>();
        qw.eq(camera.getExamRoomId() != null, Camera::getExamRoomId, camera.getExamRoomId());
        qw.eq(camera.getOnlineStatus() != null, Camera::getOnlineStatus, camera.getOnlineStatus());
        qw.like(StringUtils.isNotEmpty(camera.getDeviceName()), Camera::getDeviceName, camera.getDeviceName());
        qw.orderByAsc(Camera::getId);
        List<Camera> list = cameraService.list(qw);
        return getDataTable(list);
    }

    /** 详情 */
    @PreAuthorize("@ss.hasPermi('camera:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id)
    {
        return success(cameraService.getById(id));
    }

    /**
     * 新增设备
     *
     * 分两种情况：
     * - ZLM 里已经有这个流（比如 FFmpeg 直推），只登记，proxyKey 留空
     * - ZLM 里没有这个流，调 addStreamProxy 让它去拉，成功才落库，key 存进 proxyKey
     * 拉流失败直接报错，不写入半成品数据。
     */
    @PreAuthorize("@ss.hasPermi('camera:add')")
    @Log(title = "设备", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody Camera camera)
    {
        if (StringUtils.isEmpty(camera.getRtspUrl()) || StringUtils.isEmpty(camera.getStreamId()))
        {
            return error("视频源地址和流名不能为空");
        }
        long sameStream = cameraService.count(
                new LambdaQueryWrapper<Camera>().eq(Camera::getStreamId, camera.getStreamId()));
        if (sameStream > 0)
        {
            return error("流名 " + camera.getStreamId() + " 已被占用");
        }

        Set<String> onlineStreams = zlmService.getOnlineStreams();
        if (onlineStreams == null)
        {
            // ZLM 不可达时降级为"只登记"，避免设备根本加不进去
            log.warn("ZLM 不可达，设备 {} 只登记不拉流", camera.getStreamId());
        }
        else if (onlineStreams.contains(camera.getStreamId()))
        {
            log.info("流 {} 已存在于 ZLM，按直推模式登记", camera.getStreamId());
        }
        else
        {
            String proxyKey = zlmService.addStreamProxy(camera.getStreamId(), camera.getRtspUrl());
            if (proxyKey == null)
            {
                return error("拉流失败，请确认 RTSP 地址可访问、流名未被占用");
            }
            camera.setProxyKey(proxyKey);
        }

        camera.setCreateTime(new Date());
        camera.setOnlineStatus(0);
        return toAjax(cameraService.save(camera));
    }

    /** 修改设备 */
    @PreAuthorize("@ss.hasPermi('camera:edit')")
    @Log(title = "设备", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody Camera camera)
    {
        return toAjax(cameraService.updateById(camera));
    }

    /**
     * 删除设备：正在录制的不允许删（否则记录悬空、文件不封口）；
     * 删之前先停掉 ZLM 侧的拉流代理和流本身。
     */
    @PreAuthorize("@ss.hasPermi('camera:remove')")
    @Log(title = "设备", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        for (Long id : ids)
        {
            long recordingCount = recordSessionService.count(
                    new LambdaQueryWrapper<RecordSession>()
                            .eq(RecordSession::getCameraId, id)
                            .eq(RecordSession::getStatus, "RECORDING"));
            if (recordingCount > 0)
            {
                return error("设备 " + id + " 正在录制，请先停止录制");
            }
        }
        for (Long id : ids)
        {
            Camera camera = cameraService.getById(id);
            if (camera == null)
            {
                continue;
            }
            // 有 proxyKey 说明是本系统让 ZLM 拉的，先删代理；直推的只关流
            if (StringUtils.isNotEmpty(camera.getProxyKey()))
            {
                zlmService.delStreamProxy(camera.getProxyKey());
            }
            zlmService.closeStreams(camera.getStreamId());
        }
        return toAjax(cameraService.removeByIds(Arrays.asList(ids)));
    }

    /** 返回 HTTP-FLV 播放地址，前端不要自己拼 */
    @PreAuthorize("@ss.hasPermi('camera:query')")
    @GetMapping("/{id}/play-url")
    public AjaxResult playUrl(@PathVariable Long id)
    {
        Camera camera = cameraService.getById(id);
        if (camera == null)
        {
            return error("设备不存在");
        }
        String url = "http://" + zlmHttpHost + ":" + zlmHttpPort + "/live/" + camera.getStreamId() + ".live.flv";
        // 注意：BaseController 有 success(String) 重载，直接把字符串传进去会被当成 msg，这里手动放进 data
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", url);
        return ajax;
    }
}
