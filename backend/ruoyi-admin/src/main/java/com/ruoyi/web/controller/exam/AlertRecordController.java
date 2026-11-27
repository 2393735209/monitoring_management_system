package com.ruoyi.web.controller.exam;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.AlertRecord;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.ExamRoom;
import com.ruoyi.system.domain.ExamSession;
import com.ruoyi.system.service.IAlertRecordService;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.IExamRoomService;
import com.ruoyi.system.service.IExamSessionService;
import com.ruoyi.system.service.ZlmService;

/**
 * 异常记录（人工上报）
 *
 * 所有类型都是巡考员看到后手点的，系统不做任何自动的行为识别。
 * OFFLINE（设备离线）由在线检测任务自动写入，不接受人工提交。
 *
 * @author exam
 */
@RestController
@RequestMapping("/alert")
public class AlertRecordController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(AlertRecordController.class);

    /** 人工可选的类型；OFFLINE 只能系统生成 */
    private static final List<String> MANUAL_TYPES = Arrays.asList("SIGNAL", "TALK", "LEAVE", "OTHER");

    /** 危险程度三档，人工上报必填 */
    private static final List<String> SEVERITIES = Arrays.asList("HIGH", "SUSPECT", "LOW");

    @Autowired
    private IAlertRecordService alertRecordService;

    @Autowired
    private IExamRoomService examRoomService;

    @Autowired
    private ICameraService cameraService;

    @Autowired
    private IExamSessionService examSessionService;

    @Autowired
    private ZlmService zlmService;

    @Value("${record.root-path}")
    private String recordRootPath;

    /** 列表：按考场、类型、处理状态、日期筛选 */
    @PreAuthorize("@ss.hasPermi('alert:list')")
    @GetMapping("/list")
    public TableDataInfo list(AlertRecord query,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate)
    {
        startPage();
        LambdaQueryWrapper<AlertRecord> qw = new LambdaQueryWrapper<>();
        qw.eq(query.getExamRoomId() != null, AlertRecord::getExamRoomId, query.getExamRoomId());
        qw.eq(StringUtils.isNotEmpty(query.getAlertType()), AlertRecord::getAlertType, query.getAlertType());
        qw.eq(query.getStatus() != null, AlertRecord::getStatus, query.getStatus());
        if (StringUtils.isNotEmpty(startDate))
        {
            qw.ge(AlertRecord::getAlertTime, Timestamp.valueOf(startDate + " 00:00:00"));
        }
        if (StringUtils.isNotEmpty(endDate))
        {
            qw.le(AlertRecord::getAlertTime, Timestamp.valueOf(endDate + " 23:59:59"));
        }
        qw.orderByDesc(AlertRecord::getAlertTime);
        List<AlertRecord> list = alertRecordService.list(qw);
        return getDataTable(list);
    }

    /**
     * 人工上报异常：自动挂当前场次、自动截图（截图失败不阻塞上报）
     */
    @PreAuthorize("@ss.hasPermi('alert:add')")
    @Log(title = "异常上报", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody AlertRecord alert)
    {
        if (alert.getExamRoomId() == null)
        {
            return error("考场不能为空");
        }
        if (StringUtils.isEmpty(alert.getAlertType()) || !MANUAL_TYPES.contains(alert.getAlertType()))
        {
            return error("异常类型只能选 SIGNAL / TALK / LEAVE / OTHER");
        }
        if (StringUtils.isEmpty(alert.getSeverity()) || !SEVERITIES.contains(alert.getSeverity()))
        {
            return error("危险程度只能选 HIGH / SUSPECT / LOW");
        }
        ExamRoom room = examRoomService.getById(alert.getExamRoomId());
        if (room == null)
        {
            return error("考场不存在");
        }

        Date now = new Date();
        alert.setAlertTime(now);
        alert.setStatus(0);

        // 自动挂当前场次：未结束且计划开始时间最近的一场
        ExamSession current = examSessionService.getOne(
                new LambdaQueryWrapper<ExamSession>()
                        .eq(ExamSession::getExamRoomId, room.getId())
                        .ne(ExamSession::getPhase, "FINISHED")
                        .orderByDesc(ExamSession::getPlanStart)
                        .last("limit 1"));
        if (current != null)
        {
            alert.setSessionId(current.getId());
        }

        // 没指定摄像头就取该考场第一个
        Camera camera = null;
        if (alert.getCameraId() != null)
        {
            camera = cameraService.getById(alert.getCameraId());
        }
        if (camera == null)
        {
            camera = cameraService.getOne(
                    new LambdaQueryWrapper<Camera>()
                            .eq(Camera::getExamRoomId, room.getId())
                            .orderByAsc(Camera::getId)
                            .last("limit 1"));
        }
        if (camera != null)
        {
            alert.setCameraId(camera.getId());
            // 弹窗里预览过的那一帧优先，保证存证和巡考员看到的是同一幕；
            // 前端没传（比如别处直接调接口）才现截一张
            String snapshotPath = StringUtils.isNotEmpty(alert.getSnapshotBase64())
                    ? saveBase64Snapshot(alert.getSnapshotBase64(), room.getRoomCode(), now)
                    : takeSnapshot(camera, room.getRoomCode(), now);
            if (snapshotPath != null)
            {
                alert.setSnapshotPath(snapshotPath);
            }
        }

        return toAjax(alertRecordService.save(alert));
    }

    /** 标记已处理 */
    @PreAuthorize("@ss.hasPermi('alert:handle')")
    @Log(title = "异常处理", businessType = BusinessType.UPDATE)
    @PutMapping("/handle")
    public AjaxResult handle(@RequestBody AlertRecord alert)
    {
        if (alert.getId() == null)
        {
            return error("id 不能为空");
        }
        AlertRecord update = new AlertRecord();
        update.setId(alert.getId());
        update.setStatus(1);
        update.setHandler(StringUtils.isEmpty(alert.getHandler()) ? getUsername() : alert.getHandler());
        update.setHandleTime(new Date());
        return toAjax(alertRecordService.updateById(update));
    }

    /**
     * 上报弹窗打开时调一次：实时截一帧返回 base64 给前端预览，不落库。
     * 提交时前端把这张图原样带回来，保证存证和巡考员看到的是同一幕。
     */
    @PreAuthorize("@ss.hasPermi('alert:add')")
    @GetMapping("/snapshot/{examRoomId}")
    public AjaxResult snapshot(@PathVariable Long examRoomId)
    {
        Camera camera = cameraService.getOne(
                new LambdaQueryWrapper<Camera>()
                        .eq(Camera::getExamRoomId, examRoomId)
                        .orderByAsc(Camera::getId)
                        .last("limit 1"));
        if (camera == null)
        {
            return error("该考场还没有摄像头");
        }
        byte[] image = zlmService.snapshotFromRtsp(camera.getRtspUrl());
        if (image == null || image.length == 0)
        {
            return error("截图失败，设备可能离线");
        }
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(image));
        return ajax;
    }

    /** 现场截一帧存证；ZLM 没起或设备离线时返回 null，允许无图提交 */
    private String takeSnapshot(Camera camera, String roomCode, Date now)
    {
        if (camera == null || StringUtils.isEmpty(camera.getRtspUrl()))
        {
            return null;
        }
        // 实测 ZLM 的 getSnap 在本版本不可用，改由 ZlmService 调 ffmpeg 截图
        return writeSnapshotFile(zlmService.snapshotFromRtsp(camera.getRtspUrl()), roomCode, now);
    }

    /** 把前端预览过的 base64 落盘 */
    private String saveBase64Snapshot(String base64, String roomCode, Date now)
    {
        try
        {
            String pure = base64.replaceFirst("^data:image/[^;]+;base64,", "");
            return writeSnapshotFile(Base64.getDecoder().decode(pure), roomCode, now);
        }
        catch (IllegalArgumentException e)
        {
            log.warn("解析 base64 截图失败：{}", e.getMessage());
            return null;
        }
    }

    /** 快照统一落在 {record.root-path}/snapshot/yyyy/MM/dd/{考场号}/HHmmss.jpg */
    private String writeSnapshotFile(byte[] image, String roomCode, Date now)
    {
        if (image == null || image.length == 0)
        {
            return null;
        }
        String yyyy = new SimpleDateFormat("yyyy").format(now);
        String mm = new SimpleDateFormat("MM").format(now);
        String dd = new SimpleDateFormat("dd").format(now);
        String fileName = new SimpleDateFormat("HHmmss").format(now) + ".jpg";
        try
        {
            Path dir = Paths.get(recordRootPath, "snapshot", yyyy, mm, dd, roomCode);
            Files.createDirectories(dir);
            Files.write(dir.resolve(fileName), image);
            return "/snapshot/" + yyyy + "/" + mm + "/" + dd + "/" + roomCode + "/" + fileName;
        }
        catch (IOException e)
        {
            log.warn("保存异常快照失败：{}", e.getMessage());
            return null;
        }
    }
}
