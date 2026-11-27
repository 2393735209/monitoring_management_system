package com.ruoyi.system.task;

import java.util.Date;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.system.domain.AlertRecord;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.service.IAlertRecordService;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.ZlmService;

/**
 * 摄像头在线状态检测
 *
 * 每 30 秒查一次 ZLM 的流列表，和数据库里的 online_status 对比：
 * - 由在线变离线：更新状态，并自动写一条 OFFLINE 异常记录
 * - 由离线变在线：只更新状态
 *
 * 两个保护：
 * 1. ZLM 不可达时直接跳过本轮，避免把所有摄像头误判成离线；
 * 2. 同一设备 5 分钟内已有未处理的离线告警，不重复写。
 *
 * @author exam
 */
@Component
public class CameraStatusTask
{
    private static final Logger log = LoggerFactory.getLogger(CameraStatusTask.class);

    /** 离线告警冷却时间（分钟） */
    private static final int OFFLINE_ALERT_COOLDOWN_MINUTES = 5;

    @Autowired
    private ICameraService cameraService;

    @Autowired
    private IAlertRecordService alertRecordService;

    @Autowired
    private ZlmService zlmService;

    /** 启动 15 秒后开始，之后每 30 秒跑一次 */
    @Scheduled(initialDelay = 15_000L, fixedDelay = 30_000L)
    public void checkCameraStatus()
    {
        Set<String> onlineStreams = zlmService.getOnlineStreams();
        if (onlineStreams == null)
        {
            log.warn("ZLMediaKit 不可达，本轮摄像头状态检测跳过");
            return;
        }

        List<Camera> cameras = cameraService.list();
        for (Camera camera : cameras)
        {
            int oldStatus = camera.getOnlineStatus() == null ? 0 : camera.getOnlineStatus();
            int newStatus = onlineStreams.contains(camera.getStreamId()) ? 1 : 0;
            if (oldStatus == newStatus)
            {
                continue;
            }

            Camera update = new Camera();
            update.setId(camera.getId());
            update.setOnlineStatus(newStatus);
            cameraService.updateById(update);

            log.info("摄像头 [{}] {} 状态变更：{} -> {}",
                    camera.getStreamId(), camera.getDeviceName(), oldStatus, newStatus);

            if (newStatus == 0)
            {
                writeOfflineAlert(camera);
            }
        }
    }

    /** 设备下线时写一条异常记录，5 分钟内不重复 */
    private void writeOfflineAlert(Camera camera)
    {
        Date since = new Date(System.currentTimeMillis() - OFFLINE_ALERT_COOLDOWN_MINUTES * 60_000L);
        long existing = alertRecordService.count(
                new LambdaQueryWrapper<AlertRecord>()
                        .eq(AlertRecord::getCameraId, camera.getId())
                        .eq(AlertRecord::getAlertType, "OFFLINE")
                        .eq(AlertRecord::getStatus, 0)
                        .ge(AlertRecord::getAlertTime, since));
        if (existing > 0)
        {
            return;
        }

        AlertRecord alert = new AlertRecord();
        alert.setExamRoomId(camera.getExamRoomId());
        alert.setCameraId(camera.getId());
        alert.setAlertType("OFFLINE");
        alert.setAlertTime(new Date());
        alert.setDescription("设备离线：" + camera.getDeviceName() + "（" + camera.getStreamId() + "）");
        alert.setStatus(0);
        alertRecordService.save(alert);

        log.info("写入设备离线告警：{}", camera.getStreamId());
    }
}
