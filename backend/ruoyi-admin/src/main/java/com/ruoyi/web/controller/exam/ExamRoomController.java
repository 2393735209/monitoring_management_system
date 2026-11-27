package com.ruoyi.web.controller.exam;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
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
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.ExamRoom;
import com.ruoyi.system.domain.ExamSession;
import com.ruoyi.system.service.ICameraService;
import com.ruoyi.system.service.IExamRoomService;
import com.ruoyi.system.service.IExamSessionService;

/**
 * 考场管理
 *
 * 考场编号 room_code 建了唯一索引，重复插入会直接报数据库异常。
 *
 * @author exam
 */
@RestController
@RequestMapping("/exam/room")
public class ExamRoomController extends BaseController
{
    @Autowired
    private IExamRoomService examRoomService;

    @Autowired
    private ICameraService cameraService;

    @Autowired
    private IExamSessionService examSessionService;

    /** 列表（可按教室过滤、按考场编号搜索） */
    @PreAuthorize("@ss.hasPermi('exam:room:list')")
    @GetMapping("/list")
    public TableDataInfo list(ExamRoom examRoom)
    {
        startPage();
        LambdaQueryWrapper<ExamRoom> qw = new LambdaQueryWrapper<>();
        qw.eq(examRoom.getClassroomId() != null, ExamRoom::getClassroomId, examRoom.getClassroomId());
        qw.like(StringUtils.isNotEmpty(examRoom.getRoomCode()), ExamRoom::getRoomCode, examRoom.getRoomCode());
        qw.eq(examRoom.getStatus() != null, ExamRoom::getStatus, examRoom.getStatus());
        qw.orderByAsc(ExamRoom::getId);
        List<ExamRoom> list = examRoomService.list(qw);
        return getDataTable(list);
    }

    /** 详情 */
    @PreAuthorize("@ss.hasPermi('exam:room:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id)
    {
        return success(examRoomService.getById(id));
    }

    /** 新增 */
    @PreAuthorize("@ss.hasPermi('exam:room:add')")
    @Log(title = "考场", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody ExamRoom examRoom)
    {
        examRoom.setCreateTime(new Date());
        if (examRoom.getStatus() == null)
        {
            examRoom.setStatus(1);
        }
        return toAjax(examRoomService.save(examRoom));
    }

    /** 修改 */
    @PreAuthorize("@ss.hasPermi('exam:room:edit')")
    @Log(title = "考场", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody ExamRoom examRoom)
    {
        return toAjax(examRoomService.updateById(examRoom));
    }

    /** 删除：考场下还有摄像头或考试场次时拒绝 */
    @PreAuthorize("@ss.hasPermi('exam:room:remove')")
    @Log(title = "考场", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        for (Long id : ids)
        {
            long cameraCount = cameraService.count(
                    new LambdaQueryWrapper<Camera>().eq(Camera::getExamRoomId, id));
            if (cameraCount > 0)
            {
                return error("考场 " + id + " 下还有摄像头，不能删除");
            }
            long sessionCount = examSessionService.count(
                    new LambdaQueryWrapper<ExamSession>().eq(ExamSession::getExamRoomId, id));
            if (sessionCount > 0)
            {
                return error("考场 " + id + " 下还有考试场次，不能删除");
            }
        }
        return toAjax(examRoomService.removeByIds(Arrays.asList(ids)));
    }
}
