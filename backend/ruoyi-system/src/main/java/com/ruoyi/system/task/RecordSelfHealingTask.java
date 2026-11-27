package com.ruoyi.system.task;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.RecordSession;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.IRecordSessionService;
import com.ruoyi.system.service.ZlmService;
import com.ruoyi.system.support.RecordLiveStateHelper;

/**
 * 录制状态自愈
 *
 * 程序崩了、ZLM 重启了，库里会留下 status=RECORDING 但实际早已不录的记录。
 * 启动时扫一遍，凡是 ZLM 里已经没有对应录制的，按临时文件的最后修改时间补一个 end_time，
 * 把状态改成 COMPLETED，避免这些记录永远挂在"录制中"。
 *
 * 保护：ZLM 不可达时整轮跳过，否则会把正在录的也全部误判成孤儿。
 *
 * @author exam
 */
@Component
public class RecordSelfHealingTask implements ApplicationRunner
{
    private static final Logger log = LoggerFactory.getLogger(RecordSelfHealingTask.class);

    @Autowired
    private IRecordSessionService recordSessionService;

    @Autowired
    private ICameraService cameraService;

    @Autowired
    private ZlmService zlmService;

    @Autowired
    private RecordLiveStateHelper recordLiveStateHelper;

    @Override
    public void run(ApplicationArguments args)
    {
        try
        {
            heal();
        }
        catch (Exception e)
        {
            log.error("录制状态自愈执行失败", e);
        }
    }

    private void heal()
    {
        Set<String> onlineStreams = zlmService.getOnlineStreams();
        if (onlineStreams == null)
        {
            log.warn("ZLMediaKit 不可达，跳过录制状态自愈");
            return;
        }

        List<RecordSession> recordings = recordSessionService.list(
                new LambdaQueryWrapper<RecordSession>().eq(RecordSession::getStatus, "RECORDING"));
        if (recordings.isEmpty())
        {
            return;
        }

        for (RecordSession record : recordings)
        {
            Camera camera = cameraService.getById(record.getCameraId());
            String streamId = camera == null ? null : camera.getStreamId();
            if (streamId != null && zlmService.isRecording(streamId))
            {
                // 确实还在录，不动
                continue;
            }

            Date endTime = latestTempFileTime(streamId, record.getStartTime());
            if (endTime == null || record.getStartTime() == null || endTime.before(record.getStartTime()))
            {
                endTime = new Date();
            }
            record.setEndTime(endTime);
            record.setDurationSec((int) Math.max(
                    (endTime.getTime() - record.getStartTime().getTime()) / 1000, 0));
            record.setStatus("COMPLETED");
            recordSessionService.updateById(record);

            log.warn("录制自愈：记录 {}（流 {}）已不在录制，补记时长为 {} 秒并置 COMPLETED",
                    record.getId(), streamId, record.getDurationSec());
        }
    }

    /** 临时目录里最后一个 mp4 的修改时间，作为 endTime 的近似值 */
    private Date latestTempFileTime(String streamId, Date startTime)
    {
        if (streamId == null || startTime == null)
        {
            return null;
        }
        Path dir = recordLiveStateHelper.recordingDir(streamId, startTime);
        if (!Files.isDirectory(dir))
        {
            return null;
        }
        try (Stream<Path> files = Files.list(dir))
        {
            Optional<Path> latest = files
                    .filter(p -> p.getFileName().toString().endsWith(".mp4"))
                    .max(Comparator.comparingLong((Path p) -> p.toFile().lastModified()));
            return latest.map(p -> new Date(p.toFile().lastModified())).orElse(null);
        }
        catch (IOException e)
        {
            return null;
        }
    }
}
