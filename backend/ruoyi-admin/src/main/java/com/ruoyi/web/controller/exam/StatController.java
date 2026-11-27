package com.ruoyi.web.controller.exam;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.domain.AlertRecord;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.RecordSession;
import com.ruoyi.system.service.IAlertRecordService;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.IRecordSessionService;

/**
 * 首页统计卡片
 *
 * 对应大屏顶部统计条：在线设备数、正在录制数、今日已归档录像。
 * 今日录像只统计 COMPLETED 的，录制中的 fileSize 还在增长，算进去会来回跳。
 *
 * @author exam
 */
@RestController
@RequestMapping("/stat")
public class StatController extends BaseController
{
    @Autowired
    private ICameraService cameraService;

    @Autowired
    private IRecordSessionService recordSessionService;

    @Autowired
    private IAlertRecordService alertRecordService;

    @PreAuthorize("@ss.hasPermi('stat:overview')")
    @GetMapping("/overview")
    public AjaxResult overview()
    {
        long totalCamera = cameraService.count();
        long onlineCamera = cameraService.count(
                new LambdaQueryWrapper<Camera>().eq(Camera::getOnlineStatus, 1));
        long recordingCount = recordSessionService.count(
                new LambdaQueryWrapper<RecordSession>().eq(RecordSession::getStatus, "RECORDING"));
        long pendingAlert = alertRecordService.count(
                new LambdaQueryWrapper<AlertRecord>().eq(AlertRecord::getStatus, 0));

        Date todayStart = Date.from(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant());
        List<RecordSession> todayRecords = recordSessionService.list(
                new LambdaQueryWrapper<RecordSession>()
                        .ge(RecordSession::getStartTime, todayStart)
                        .eq(RecordSession::getStatus, "COMPLETED"));
        long todaySize = todayRecords.stream()
                .filter(r -> r.getFileSize() != null)
                .mapToLong(RecordSession::getFileSize)
                .sum();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalCamera", totalCamera);
        data.put("onlineCamera", onlineCamera);
        data.put("recordingCount", recordingCount);
        data.put("todayRecordCount", todayRecords.size());
        data.put("todayRecordSize", todaySize);
        data.put("pendingAlertCount", pendingAlert);
        return success(data);
    }
}
