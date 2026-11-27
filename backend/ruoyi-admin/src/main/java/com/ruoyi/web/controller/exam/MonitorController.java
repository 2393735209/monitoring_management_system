package com.ruoyi.web.controller.exam;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.system.domain.AlertRecord;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.ExamRoom;
import com.ruoyi.system.domain.ExamSession;
import com.ruoyi.system.domain.OccupancyStat;
import com.ruoyi.system.domain.RecordSession;
import com.ruoyi.system.service.IAlertRecordService;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.IExamRoomService;
import com.ruoyi.system.service.IExamSessionService;
import com.ruoyi.system.service.IOccupancyStatService;
import com.ruoyi.system.service.IRecordSessionService;
import com.ruoyi.system.support.RecordLiveStateHelper;

/**
 * 监控大屏接口
 *
 * 一格 = 一个考场（只取启用状态的考场，按 id 排序取前 4 个），
 * 每个考场取 id 最小的那个摄像头作为主画面。
 *
 * - /monitor/grid   大屏初始化：考场 + 摄像头 + 播放地址 + 当前场次 + 在座人数
 * - /monitor/status 3 秒轮询：在线状态、录制状态、实时时长与文件大小、在座人数
 *
 * @author exam
 */
@RestController
@RequestMapping("/monitor")
public class MonitorController extends BaseController
{
    /** 最多 6 格（3×2）：再多解码压力就上来了，文档里的红线是 9 分屏 */
    private static final int GRID_SIZE = 6;

    @Autowired
    private IExamRoomService examRoomService;

    @Autowired
    private IAlertRecordService alertRecordService;

    @Autowired
    private ICameraService cameraService;

    @Autowired
    private IExamSessionService examSessionService;

    @Autowired
    private IRecordSessionService recordSessionService;

    @Autowired
    private IOccupancyStatService occupancyStatService;

    @Autowired
    private RecordLiveStateHelper recordLiveStateHelper;

    @Value("${zlm.http-host}")
    private String zlmHttpHost;

    @Value("${zlm.http-port}")
    private String zlmHttpPort;

    /**
     * 总览页数据：顶部横幅统计 + 右侧最新动态
     *
     * 动态由录像记录和异常记录各取最近 5 条，按时间倒序合并取前 6 条。
     */
    @PreAuthorize("@ss.hasPermi('monitor:overview')")
    @GetMapping("/overview")
    public AjaxResult overview()
    {
        Date todayStart = Date.from(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant());

        // 今日场次总数
        long todayTotal = examSessionService.count(
                new LambdaQueryWrapper<ExamSession>().ge(ExamSession::getPlanStart, todayStart));
        // 其中还没结束的（待考/发卷/考试中/收卷），文案说"正在进行"只能用这个数
        long ongoingCount = examSessionService.count(
                new LambdaQueryWrapper<ExamSession>()
                        .ge(ExamSession::getPlanStart, todayStart)
                        .ne(ExamSession::getPhase, "FINISHED"));

        // 在场考生：只算今天的统计，昨天的旧数据不能当"现在有这么多人"
        long studentCount = 0;
        for (ExamRoom room : gridRooms())
        {
            OccupancyStat stat = occupancyStatService.getOne(
                    new LambdaQueryWrapper<OccupancyStat>()
                            .eq(OccupancyStat::getExamRoomId, room.getId())
                            .ge(OccupancyStat::getStatTime, todayStart)
                            .orderByDesc(OccupancyStat::getStatTime)
                            .last("limit 1"));
            if (stat != null && stat.getPersonCount() != null)
            {
                studentCount += stat.getPersonCount();
            }
        }

        long totalCamera = cameraService.count();
        long onlineCamera = cameraService.count(
                new LambdaQueryWrapper<Camera>().eq(Camera::getOnlineStatus, 1));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("todaySessionCount", todayTotal);
        data.put("ongoingSessionCount", ongoingCount);
        data.put("todayStudentCount", studentCount);
        data.put("totalCamera", totalCamera);
        data.put("onlineCamera", onlineCamera);
        data.put("activities", buildActivities());
        return success(data);
    }

    /** 最近动态：录像 + 异常混合，按时间倒序取 6 条 */
    private List<Map<String, Object>> buildActivities()
    {
        List<Map<String, Object>> list = new ArrayList<>();
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm");

        List<RecordSession> records = recordSessionService.list(
                new LambdaQueryWrapper<RecordSession>()
                        .orderByDesc(RecordSession::getStartTime)
                        .last("limit 5"));
        for (RecordSession record : records)
        {
            if (record.getStartTime() == null)
            {
                continue;
            }
            ExamRoom room = examRoomService.getById(record.getExamRoomId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", "record");
            item.put("title", "录像开始");
            item.put("desc", (room == null ? "未知考场" : room.getRoomCode()) + " · 录制中");
            item.put("time", hm.format(record.getStartTime()));
            item.put("_ts", record.getStartTime().getTime());
            list.add(item);
        }

        List<AlertRecord> alerts = alertRecordService.list(
                new LambdaQueryWrapper<AlertRecord>()
                        .orderByDesc(AlertRecord::getAlertTime)
                        .last("limit 5"));
        for (AlertRecord alert : alerts)
        {
            if (alert.getAlertTime() == null)
            {
                continue;
            }
            ExamRoom room = examRoomService.getById(alert.getExamRoomId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", "alert");
            item.put("title", alertTypeName(alert.getAlertType()));
            item.put("desc", (room == null ? "未知考场" : room.getRoomCode()) + " · " + alert.getDescription());
            item.put("time", hm.format(alert.getAlertTime()));
            item.put("_ts", alert.getAlertTime().getTime());
            list.add(item);
        }

        list.sort((a, b) -> Long.compare((Long) b.get("_ts"), (Long) a.get("_ts")));
        List<Map<String, Object>> top = list.size() > 6 ? new ArrayList<>(list.subList(0, 6)) : list;
        top.forEach(item -> item.remove("_ts"));
        return top;
    }

    private String alertTypeName(String type)
    {
        if (type == null)
        {
            return "异常";
        }
        switch (type)
        {
            case "OFFLINE":
                return "设备离线";
            case "SIGNAL":
                return "画面异常";
            case "TALK":
                return "交头接耳";
            case "LEAVE":
                return "离座走动";
            default:
                return "其他异常";
        }
    }

    /** 大屏初始化 */
    @PreAuthorize("@ss.hasPermi('monitor:grid')")
    @GetMapping("/grid")
    public AjaxResult grid()
    {
        List<Map<String, Object>> cells = new ArrayList<>();
        for (ExamRoom room : gridRooms())
        {
            Map<String, Object> cell = new LinkedHashMap<>();
            cell.put("examRoomId", room.getId());
            cell.put("roomCode", room.getRoomCode());
            cell.put("seatCount", room.getSeatCount());

            Camera camera = firstCamera(room.getId());
            if (camera != null)
            {
                cell.put("cameraId", camera.getId());
                cell.put("deviceName", camera.getDeviceName());
                cell.put("streamId", camera.getStreamId());
                cell.put("onlineStatus", camera.getOnlineStatus());
                cell.put("playUrl", playUrl(camera.getStreamId()));
            }
            else
            {
                cell.put("cameraId", null);
                cell.put("onlineStatus", 0);
                cell.put("playUrl", null);
            }

            // 优先取未结束的场次；没有就取最近一场（可能已结束），避免明明有场次却显示"暂无场次"
            ExamSession session = currentSession(room.getId());
            if (session == null)
            {
                session = latestSession(room.getId());
            }
            cell.put("sessionId", session == null ? null : session.getId());
            cell.put("phase", session == null ? null : session.getPhase());
            cell.put("subject", session == null ? null : session.getSubject());

            RecordSession recording = recordingOf(camera);
            cell.put("recording", recording != null);
            cell.put("recordId", recording == null ? null : recording.getId());

            OccupancyStat stat = latestOccupancy(room.getId());
            cell.put("personCount", stat == null ? null : stat.getPersonCount());

            cells.add(cell);
        }
        return success(cells);
    }

    /** 3 秒轮询：只返回会变的东西 */
    @PreAuthorize("@ss.hasPermi('monitor:status')")
    @GetMapping("/status")
    public AjaxResult status()
    {
        List<Map<String, Object>> items = new ArrayList<>();
        for (ExamRoom room : gridRooms())
        {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("examRoomId", room.getId());
            item.put("roomCode", room.getRoomCode());
            item.put("seatCount", room.getSeatCount());

            Camera camera = firstCamera(room.getId());
            item.put("onlineStatus", camera == null ? 0 : camera.getOnlineStatus());

            RecordSession recording = recordingOf(camera);
            if (recording != null)
            {
                // 录制中的时长和文件大小都是实时算的，库里没有
                recordLiveStateHelper.fill(recording);
                item.put("recording", true);
                item.put("recordId", recording.getId());
                item.put("durationSec", recording.getDurationSec());
                item.put("fileSize", recording.getFileSize());
            }
            else
            {
                item.put("recording", false);
                item.put("recordId", null);
                item.put("durationSec", 0);
                item.put("fileSize", 0);
            }

            OccupancyStat stat = latestOccupancy(room.getId());
            item.put("personCount", stat == null ? 0 : stat.getPersonCount());

            items.add(item);
        }
        return success(items);
    }

    // ==================== 内部方法 ====================

    /** 只取启用的考场，按 id 排序取前 4 个 */
    private List<ExamRoom> gridRooms()
    {
        return examRoomService.list(
                new LambdaQueryWrapper<ExamRoom>()
                        .eq(ExamRoom::getStatus, 1)
                        .orderByAsc(ExamRoom::getId)
                        .last("limit " + GRID_SIZE));
    }

    private Camera firstCamera(Long examRoomId)
    {
        return cameraService.getOne(
                new LambdaQueryWrapper<Camera>()
                        .eq(Camera::getExamRoomId, examRoomId)
                        .orderByAsc(Camera::getId)
                        .last("limit 1"));
    }

    /** 当前场次：未结束且计划开始时间最近的一场 */
    private ExamSession currentSession(Long examRoomId)
    {
        return examSessionService.getOne(
                new LambdaQueryWrapper<ExamSession>()
                        .eq(ExamSession::getExamRoomId, examRoomId)
                        .ne(ExamSession::getPhase, "FINISHED")
                        .orderByDesc(ExamSession::getPlanStart)
                        .last("limit 1"));
    }

    /** 最近一场，含已结束的，用于没有进行中场次时兜底显示 */
    private ExamSession latestSession(Long examRoomId)
    {
        return examSessionService.getOne(
                new LambdaQueryWrapper<ExamSession>()
                        .eq(ExamSession::getExamRoomId, examRoomId)
                        .orderByDesc(ExamSession::getPlanStart)
                        .last("limit 1"));
    }

    private RecordSession recordingOf(Camera camera)
    {
        if (camera == null)
        {
            return null;
        }
        return recordSessionService.getOne(
                new LambdaQueryWrapper<RecordSession>()
                        .eq(RecordSession::getCameraId, camera.getId())
                        .eq(RecordSession::getStatus, "RECORDING")
                        .orderByDesc(RecordSession::getStartTime)
                        .last("limit 1"));
    }

    private OccupancyStat latestOccupancy(Long examRoomId)
    {
        return occupancyStatService.getOne(
                new LambdaQueryWrapper<OccupancyStat>()
                        .eq(OccupancyStat::getExamRoomId, examRoomId)
                        .orderByDesc(OccupancyStat::getStatTime)
                        .last("limit 1"));
    }

    private String playUrl(String streamId)
    {
        return "http://" + zlmHttpHost + ":" + zlmHttpPort + "/live/" + streamId + ".live.flv";
    }
}
