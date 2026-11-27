package com.ruoyi.system.service.impl;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.ExamRoom;
import com.ruoyi.system.domain.ExamSession;
import com.ruoyi.system.domain.RecordSession;
import com.ruoyi.system.mapper.RecordSessionMapper;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.IExamRoomService;
import com.ruoyi.system.service.IExamSessionService;
import com.ruoyi.system.service.IRecordSessionService;
import com.ruoyi.system.service.ZlmService;
import com.ruoyi.system.support.RecordLiveStateHelper;

/**
 * 录制会话 Service 实现
 *
 * @author exam
 */
@Service
public class RecordSessionServiceImpl extends ServiceImpl<RecordSessionMapper, RecordSession> implements IRecordSessionService
{
    private static final Logger log = LoggerFactory.getLogger(RecordSessionServiceImpl.class);

    @Autowired
    private ZlmService zlmService;

    @Autowired
    private ICameraService cameraService;

    @Autowired
    private IExamRoomService examRoomService;

    @Autowired
    private IExamSessionService examSessionService;

    @Autowired
    private RecordLiveStateHelper recordLiveStateHelper;

    @Value("${record.root-path}")
    private String recordRootPath;

    @Override
    public RecordSession startRecording(Camera camera)
    {
        if (camera == null || camera.getStreamId() == null)
        {
            return null;
        }
        long running = count(new LambdaQueryWrapper<RecordSession>()
                .eq(RecordSession::getCameraId, camera.getId())
                .eq(RecordSession::getStatus, "RECORDING"));
        if (running > 0)
        {
            return null;
        }
        if (!zlmService.startRecord(camera.getStreamId()))
        {
            log.warn("ZLM 开始录制失败，stream={}", camera.getStreamId());
            return null;
        }

        RecordSession record = new RecordSession();
        record.setCameraId(camera.getId());
        record.setExamRoomId(camera.getExamRoomId());
        record.setStartTime(new Date());
        record.setStatus("RECORDING");
        record.setTriggerType("MANUAL");

        // 自动挂当前场次：未结束且计划开始时间最近的一场
        ExamSession current = examSessionService.getOne(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamRoomId, camera.getExamRoomId())
                .ne(ExamSession::getPhase, "FINISHED")
                .orderByDesc(ExamSession::getPlanStart)
                .last("limit 1"));
        if (current != null)
        {
            record.setSessionId(current.getId());
        }
        save(record);
        return record;
    }

    @Override
    public RecordSession stopRecording(RecordSession record, Camera camera)
    {
        if (record == null || camera == null)
        {
            return record;
        }
        if (!zlmService.stopRecord(camera.getStreamId()))
        {
            log.warn("ZLM 停止录制失败，stream={}", camera.getStreamId());
        }

        Path sealed = waitForSealedFile(camera.getStreamId(), record.getStartTime());
        Date endTime = new Date();
        record.setEndTime(endTime);
        record.setDurationSec((int) Math.max((endTime.getTime() - record.getStartTime().getTime()) / 1000, 0));
        record.setStatus("COMPLETED");

        if (sealed == null)
        {
            updateById(record);
            log.error("停止录制后没找到封口文件，stream={}", camera.getStreamId());
            return record;
        }

        String datePath = new SimpleDateFormat("yyyy/MM/dd").format(record.getStartTime());
        String[] parts = datePath.split("/");
        ExamRoom room = examRoomService.getById(record.getExamRoomId());
        String roomCode = room != null ? room.getRoomCode() : ("room" + record.getExamRoomId());
        // 时分秒，避免同一分钟内录两段同名覆盖
        String baseName = new SimpleDateFormat("HHmmss").format(record.getStartTime())
                + "_" + new SimpleDateFormat("HHmmss").format(endTime);

        try
        {
            Path targetDir = Paths.get(recordRootPath, parts[0], parts[1], parts[2], roomCode);
            Files.createDirectories(targetDir);
            Path target = targetDir.resolve(baseName + ".mp4");
            Files.move(sealed, target, StandardCopyOption.REPLACE_EXISTING);

            String relative = "/" + datePath + "/" + roomCode + "/" + baseName + ".mp4";
            String thumbRelative = null;
            byte[] thumb = zlmService.snapshotFromFile(target.toString());
            if (thumb != null)
            {
                Files.write(targetDir.resolve(baseName + ".jpg"), thumb);
                thumbRelative = "/" + datePath + "/" + roomCode + "/" + baseName + ".jpg";
            }

            record.setFilePath(relative);
            record.setThumbPath(thumbRelative);
            record.setFileSize(Files.size(target));
        }
        catch (IOException e)
        {
            log.error("搬运录像失败：{}", e.getMessage());
        }
        updateById(record);
        return record;
    }

    @Override
    public void startRecordingForRoom(Long examRoomId)
    {
        List<Camera> cameras = cameraService.list(new LambdaQueryWrapper<Camera>()
                .eq(Camera::getExamRoomId, examRoomId));
        if (cameras.isEmpty())
        {
            log.info("考场 {} 下没有摄像头，跳过自动录制", examRoomId);
            return;
        }
        for (Camera camera : cameras)
        {
            try
            {
                RecordSession record = startRecording(camera);
                log.info("考场 {} 自动录制 {}：{}", examRoomId, camera.getStreamId(),
                        record == null ? "跳过（已在录或开录失败）" : "已开始，recordId=" + record.getId());
            }
            catch (Exception e)
            {
                // 单路失败不能让阶段切换失败
                log.warn("考场 {} 摄像头 {} 自动录制失败：{}", examRoomId, camera.getStreamId(), e.getMessage());
            }
        }
    }

    @Async
    @Override
    public void stopRecordingForRoom(Long examRoomId)
    {
        List<RecordSession> running = list(new LambdaQueryWrapper<RecordSession>()
                .eq(RecordSession::getExamRoomId, examRoomId)
                .eq(RecordSession::getStatus, "RECORDING"));
        if (running.isEmpty())
        {
            log.info("考场 {} 没有正在录制的记录", examRoomId);
            return;
        }
        for (RecordSession record : running)
        {
            try
            {
                Camera camera = cameraService.getById(record.getCameraId());
                stopRecording(record, camera);
                log.info("考场 {} 录制 {} 已停止并归档：{}", examRoomId, record.getId(), record.getFilePath());
            }
            catch (Exception e)
            {
                log.warn("考场 {} 停止录制 {} 失败：{}", examRoomId, record.getId(), e.getMessage());
            }
        }
    }

    /** 轮询等待 ZLM 完成封口（文件名去掉前导点） */
    private Path waitForSealedFile(String streamId, Date startTime)
    {
        Path dir = recordLiveStateHelper.recordingDir(streamId, startTime);
        long minModified = startTime.getTime() - 10_000L;
        for (int attempt = 0; attempt < 10; attempt++)
        {
            try (Stream<Path> files = Files.list(dir))
            {
                Optional<Path> sealed = files
                        .filter(p -> {
                            String name = p.getFileName().toString();
                            return !name.startsWith(".") && name.endsWith(".mp4");
                        })
                        .filter(p -> p.toFile().lastModified() >= minModified)
                        .max((a, b) -> Long.compare(a.toFile().lastModified(), b.toFile().lastModified()));
                if (sealed.isPresent())
                {
                    return sealed.get();
                }
            }
            catch (IOException e)
            {
                log.debug("录像目录暂不可读：{}", dir);
            }
            try
            {
                Thread.sleep(1000);
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }
}
