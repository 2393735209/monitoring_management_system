package com.ruoyi.web.controller.exam;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.annotation.Log;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.enums.BusinessType;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.ExamRoom;
import com.ruoyi.system.domain.ExamSession;
import com.ruoyi.system.domain.RecordSession;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.IExamRoomService;
import com.ruoyi.system.service.IExamSessionService;
import com.ruoyi.system.service.IRecordSessionService;
import com.ruoyi.system.service.ZlmService;
import com.ruoyi.system.support.RecordLiveStateHelper;

/**
 * 录制与回溯
 *
 * 录制链路：startRecord（ZLM 写临时目录）→ stopRecord（等封口）→
 * 搬运到 record.root-path → ffmpeg 抽缩略图 → 更新记录为 COMPLETED。
 *
 * @author exam
 */
@RestController
@RequestMapping("/record")
public class RecordSessionController extends BaseController
{
    private static final Logger log = LoggerFactory.getLogger(RecordSessionController.class);

    @Autowired
    private IRecordSessionService recordSessionService;

    @Autowired
    private ICameraService cameraService;

    @Autowired
    private IExamRoomService examRoomService;

    @Autowired
    private IExamSessionService examSessionService;

    @Autowired
    private ZlmService zlmService;

    /** 归档根目录，数据库只存相对路径 */
    @Value("${record.root-path}")
    private String recordRootPath;

    @Autowired
    private RecordLiveStateHelper recordLiveStateHelper;

    // ==================== 录制控制 ====================

    /** 开始录制：先让 ZLM 开录，成功后再写库 */
    @PreAuthorize("@ss.hasPermi('record:start')")
    @Log(title = "开始录制", businessType = BusinessType.INSERT)
    @PostMapping("/start")
    public AjaxResult start(@RequestBody Map<String, Object> body)
    {
        Long cameraId = toLong(body.get("cameraId"));
        if (cameraId == null)
        {
            return error("cameraId 不能为空");
        }
        Camera camera = cameraService.getById(cameraId);
        if (camera == null)
        {
            return error("设备不存在");
        }
        // 录制流程在 Service 里，监控页按钮和阶段切换共用同一套逻辑
        RecordSession record = recordSessionService.startRecording(camera);
        if (record == null)
        {
            return error("开始录制失败（可能已在录制，或该路流不在线）");
        }
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", record.getId());
        return ajax;
    }

    /** 停止录制：等封口 → 搬运 → 缩略图 → 写库 */
    @PreAuthorize("@ss.hasPermi('record:stop')")
    @Log(title = "停止录制", businessType = BusinessType.UPDATE)
    @PostMapping("/stop")
    public AjaxResult stop(@RequestBody Map<String, Object> body)
    {
        Long cameraId = toLong(body.get("cameraId"));
        if (cameraId == null)
        {
            return error("cameraId 不能为空");
        }
        RecordSession record = recordSessionService.getOne(
                new LambdaQueryWrapper<RecordSession>()
                        .eq(RecordSession::getCameraId, cameraId)
                        .eq(RecordSession::getStatus, "RECORDING")
                        .orderByDesc(RecordSession::getStartTime)
                        .last("limit 1"));
        if (record == null)
        {
            return error("该设备没有正在录制的记录");
        }
        Camera camera = cameraService.getById(cameraId);
        if (camera == null)
        {
            return error("设备不存在");
        }
        RecordSession updated = recordSessionService.stopRecording(record, camera);
        if (updated.getFilePath() == null)
        {
            return error("已停止录制，但没有找到录像文件，请检查 zlm.record-root 配置");
        }
        return success(updated);
    }

    // ==================== 查询与归档 ====================

    /** 归档列表：按考场、日期、场次、状态筛选；录制中的记录补上实时时长和文件大小 */
    @PreAuthorize("@ss.hasPermi('record:list')")
    @GetMapping("/list")
    public TableDataInfo list(RecordSession query,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate)
    {
        startPage();
        LambdaQueryWrapper<RecordSession> qw = new LambdaQueryWrapper<>();
        qw.eq(query.getExamRoomId() != null, RecordSession::getExamRoomId, query.getExamRoomId());
        qw.eq(query.getSessionId() != null, RecordSession::getSessionId, query.getSessionId());
        qw.eq(StringUtils.isNotEmpty(query.getStatus()), RecordSession::getStatus, query.getStatus());
        if (StringUtils.isNotEmpty(startDate))
        {
            qw.ge(RecordSession::getStartTime, Timestamp.valueOf(startDate + " 00:00:00"));
        }
        if (StringUtils.isNotEmpty(endDate))
        {
            qw.le(RecordSession::getStartTime, Timestamp.valueOf(endDate + " 23:59:59"));
        }
        qw.orderByDesc(RecordSession::getStartTime);
        List<RecordSession> list = recordSessionService.list(qw);
        list.forEach(recordLiveStateHelper::fill);
        return getDataTable(list);
    }

    /**
     * 归档分组：按考试场次聚合，一场考试可能覆盖多个考场。
     * 每组带汇总（考场数、总大小、状态）和明细，前端用它渲染可展开的分组表。
     */
    @PreAuthorize("@ss.hasPermi('record:list')")
    @GetMapping("/grouped")
    public AjaxResult grouped()
    {
        List<RecordSession> all = recordSessionService.list(
                new LambdaQueryWrapper<RecordSession>().orderByDesc(RecordSession::getStartTime));
        all.forEach(recordLiveStateHelper::fill);

        Map<Long, List<RecordSession>> bySession = new LinkedHashMap<>();
        List<RecordSession> orphan = new ArrayList<>();
        for (RecordSession record : all)
        {
            if (record.getSessionId() == null)
            {
                orphan.add(record);
            }
            else
            {
                bySession.computeIfAbsent(record.getSessionId(), k -> new ArrayList<>()).add(record);
            }
        }

        List<Map<String, Object>> groups = new ArrayList<>();
        bySession.forEach((sessionId, records) -> groups.add(buildGroup(sessionId, records)));
        if (!orphan.isEmpty())
        {
            groups.add(buildGroup(null, orphan));
        }
        return success(groups);
    }

    private Map<String, Object> buildGroup(Long sessionId, List<RecordSession> records)
    {
        Map<String, Object> group = new LinkedHashMap<>();
        group.put("sessionId", sessionId);

        String name = "未关联场次";
        String subject = "";
        String date = "";
        if (sessionId != null)
        {
            ExamSession session = examSessionService.getById(sessionId);
            if (session != null)
            {
                name = StringUtils.isNotEmpty(session.getName()) ? session.getName() : ("场次 " + sessionId);
                subject = session.getSubject();
                if (session.getPlanStart() != null)
                {
                    date = new SimpleDateFormat("yyyy-MM-dd").format(session.getPlanStart());
                }
            }
        }
        group.put("name", name);
        group.put("subject", subject);
        group.put("date", date);

        Set<Long> rooms = new HashSet<>();
        long totalSize = 0L;
        int recordingCount = 0;
        for (RecordSession record : records)
        {
            rooms.add(record.getExamRoomId());
            if (record.getFileSize() != null)
            {
                totalSize += record.getFileSize();
            }
            if ("RECORDING".equals(record.getStatus()))
            {
                recordingCount++;
            }
        }
        group.put("roomCount", rooms.size());
        group.put("recordCount", records.size());
        group.put("totalSize", totalSize);
        group.put("status", recordingCount > 0 ? "RECORDING" : "ARCHIVED");

        List<Map<String, Object>> details = new ArrayList<>();
        for (RecordSession record : records)
        {
            ExamRoom room = examRoomService.getById(record.getExamRoomId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", record.getId());
            item.put("roomCode", room != null ? room.getRoomCode() : "-");
            item.put("startTime", record.getStartTime() == null ? ""
                    : new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(record.getStartTime()));
            item.put("durationSec", record.getDurationSec());
            item.put("fileSize", record.getFileSize());
            item.put("filePath", record.getFilePath());
            item.put("thumbPath", record.getThumbPath());
            item.put("status", record.getStatus());
            details.add(item);
        }
        group.put("records", details);
        return group;
    }

    /** 详情 */
    @PreAuthorize("@ss.hasPermi('record:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id)
    {
        RecordSession record = recordSessionService.getById(id);
        if (record != null)
        {
            recordLiveStateHelper.fill(record);
        }
        return success(record);
    }

    /** 手工登记一条录制记录（联调期用，不调 ZLM） */
    @PreAuthorize("@ss.hasPermi('record:add')")
    @Log(title = "录制记录", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody RecordSession record)
    {
        if (record.getCameraId() == null)
        {
            return error("cameraId 不能为空");
        }
        Camera camera = cameraService.getById(record.getCameraId());
        if (camera == null)
        {
            return error("设备不存在");
        }
        record.setExamRoomId(camera.getExamRoomId());
        if (record.getStartTime() == null)
        {
            record.setStartTime(new Date());
        }
        if (StringUtils.isEmpty(record.getStatus()))
        {
            record.setStatus("RECORDING");
        }
        if (StringUtils.isEmpty(record.getTriggerType()))
        {
            record.setTriggerType("MANUAL");
        }
        return toAjax(recordSessionService.save(record));
    }

    /** 修改录制记录（联调修正用） */
    @PreAuthorize("@ss.hasPermi('record:edit')")
    @Log(title = "录制记录", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody RecordSession record)
    {
        return toAjax(recordSessionService.updateById(record));
    }

    /** 删除录像：先删磁盘文件（含缩略图），再删数据库记录 */
    @PreAuthorize("@ss.hasPermi('record:remove')")
    @Log(title = "录制记录", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        for (Long id : ids)
        {
            RecordSession record = recordSessionService.getById(id);
            if (record == null)
            {
                continue;
            }
            deleteQuietly(record.getFilePath());
            deleteQuietly(record.getThumbPath());
        }
        return toAjax(recordSessionService.removeByIds(Arrays.asList(ids)));
    }

    /** 返回归档录像的相对访问地址，前端通过 /record 代理读取 */
    @PreAuthorize("@ss.hasPermi('record:query')")
    @GetMapping("/{id}/play-url")
    public AjaxResult playUrl(@PathVariable Long id)
    {
        RecordSession record = recordSessionService.getById(id);
        if (record == null || StringUtils.isEmpty(record.getFilePath()))
        {
            return error("录像文件不存在");
        }
        AjaxResult ajax = AjaxResult.success();
        ajax.put("data", "/record" + record.getFilePath());
        return ajax;
    }

    // ==================== 内部方法 ====================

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
                        .max(Comparator.comparingLong((Path p) -> p.toFile().lastModified()));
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

    private int secondsBetween(Date start, Date end)
    {
        if (start == null || end == null)
        {
            return 0;
        }
        return (int) Math.max((end.getTime() - start.getTime()) / 1000, 0);
    }

    private Long toLong(Object value)
    {
        if (value == null)
        {
            return null;
        }
        try
        {
            return Long.valueOf(value.toString());
        }
        catch (NumberFormatException e)
        {
            return null;
        }
    }

    /** 删文件，不存在或失败都不影响主流程 */
    private void deleteQuietly(String relativePath)
    {
        if (StringUtils.isEmpty(relativePath))
        {
            return;
        }
        try
        {
            Files.deleteIfExists(Paths.get(recordRootPath + relativePath));
        }
        catch (IOException e)
        {
            log.warn("删除文件失败 {}：{}", relativePath, e.getMessage());
        }
    }
}
