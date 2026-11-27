package com.ruoyi.web.controller.exam;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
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
import com.ruoyi.system.domain.ExamSession;
import com.ruoyi.system.service.IExamSessionService;
import com.ruoyi.system.service.IRecordSessionService;

/**
 * 考试场次与阶段控制
 *
 * 阶段只能相邻切换，不允许跨级；切换时只更新 phase 与 phaseChangeTime，
 * 不写 alert_record（操作留痕交给若依的 @Log）。
 *
 * @author exam
 */
@RestController
@RequestMapping("/session")
public class ExamSessionController extends BaseController
{
    /** 阶段顺序，索引相邻才允许切换 */
    private static final List<String> PHASES = Arrays.asList(
            "PENDING", "DISTRIBUTING", "IN_PROGRESS", "COLLECTING", "FINISHED");

    @Autowired
    private IExamSessionService examSessionService;

    @Autowired
    private IRecordSessionService recordSessionService;

    /** 列表（按考场过滤） */
    @PreAuthorize("@ss.hasPermi('session:list')")
    @GetMapping("/list")
    public TableDataInfo list(ExamSession session)
    {
        startPage();
        LambdaQueryWrapper<ExamSession> qw = new LambdaQueryWrapper<>();
        qw.eq(session.getExamRoomId() != null, ExamSession::getExamRoomId, session.getExamRoomId());
        qw.eq(session.getPhase() != null, ExamSession::getPhase, session.getPhase());
        qw.orderByDesc(ExamSession::getPlanStart).orderByDesc(ExamSession::getId);
        List<ExamSession> list = examSessionService.list(qw);
        return getDataTable(list);
    }

    /** 详情 */
    @PreAuthorize("@ss.hasPermi('session:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id)
    {
        return success(examSessionService.getById(id));
    }

    /** 新增场次，默认待考 */
    @PreAuthorize("@ss.hasPermi('session:add')")
    @Log(title = "考试场次", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody ExamSession session)
    {
        session.setCreateTime(new Date());
        if (session.getPhase() == null)
        {
            session.setPhase("PENDING");
            session.setPhaseChangeTime(new Date());
        }
        return toAjax(examSessionService.save(session));
    }

    /** 修改场次 */
    @PreAuthorize("@ss.hasPermi('session:edit')")
    @Log(title = "考试场次", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody ExamSession session)
    {
        return toAjax(examSessionService.updateById(session));
    }

    /** 删除场次 */
    @PreAuthorize("@ss.hasPermi('session:remove')")
    @Log(title = "考试场次", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        return toAjax(examSessionService.removeByIds(Arrays.asList(ids)));
    }

    /** 切换阶段：只允许相邻前进或后退一步 */
    @PreAuthorize("@ss.hasPermi('session:edit')")
    @Log(title = "考试阶段", businessType = BusinessType.UPDATE)
    @PostMapping("/{id}/phase")
    public AjaxResult changePhase(@PathVariable Long id, @RequestBody Map<String, String> body)
    {
        String targetPhase = body.get("targetPhase");
        int targetIndex = PHASES.indexOf(targetPhase);
        if (targetIndex < 0)
        {
            return error("非法的阶段值：" + targetPhase);
        }
        ExamSession session = examSessionService.getById(id);
        if (session == null)
        {
            return error("场次不存在");
        }
        // 已结束是终态：再改回去会让"结束"这个动作失去意义，也查不清历史
        if ("FINISHED".equals(session.getPhase()))
        {
            return error("考试已结束，阶段不可再变更");
        }
        int currentIndex = PHASES.indexOf(session.getPhase());
        if (currentIndex >= 0 && Math.abs(targetIndex - currentIndex) != 1)
        {
            return error("只能切换到相邻阶段：当前 " + session.getPhase() + "，目标 " + targetPhase);
        }
        session.setPhase(targetPhase);
        session.setPhaseChangeTime(new Date());
        boolean updated = examSessionService.updateById(session);

        // 阶段联动录制：切到「考试中」自动开录该考场全部摄像头，
        // 切到「收卷」自动停录并归档。录制是考试流程的产物，不该让人去监控页挨个点。
        if (updated)
        {
            if ("IN_PROGRESS".equals(targetPhase))
            {
                recordSessionService.startRecordingForRoom(session.getExamRoomId());
            }
            else if ("COLLECTING".equals(targetPhase))
            {
                // 停录要等封口和搬运，走异步，不阻塞切阶段
                recordSessionService.stopRecordingForRoom(session.getExamRoomId());
            }
        }
        return toAjax(updated);
    }

    /** 查某考场当前场次：未结束且计划开始时间最近的一场 */
    @PreAuthorize("@ss.hasPermi('session:query')")
    @GetMapping("/current/{roomId}")
    public AjaxResult current(@PathVariable Long roomId)
    {
        ExamSession session = examSessionService.getOne(
                new LambdaQueryWrapper<ExamSession>()
                        .eq(ExamSession::getExamRoomId, roomId)
                        .ne(ExamSession::getPhase, "FINISHED")
                        .orderByDesc(ExamSession::getPlanStart)
                        .last("limit 1"));
        return success(session);
    }
}
