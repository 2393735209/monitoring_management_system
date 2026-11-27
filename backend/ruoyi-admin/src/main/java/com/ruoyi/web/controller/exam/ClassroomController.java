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
import com.ruoyi.system.domain.Classroom;
import com.ruoyi.system.domain.ExamRoom;
import com.ruoyi.system.service.IClassroomService;
import com.ruoyi.system.service.IExamRoomService;

/**
 * 教室管理
 *
 * @author exam
 */
@RestController
@RequestMapping("/exam/classroom")
public class ClassroomController extends BaseController
{
    @Autowired
    private IClassroomService classroomService;

    @Autowired
    private IExamRoomService examRoomService;

    /** 列表（可按楼栋过滤、按房间号搜索） */
    @PreAuthorize("@ss.hasPermi('exam:classroom:list')")
    @GetMapping("/list")
    public TableDataInfo list(Classroom classroom)
    {
        startPage();
        LambdaQueryWrapper<Classroom> qw = new LambdaQueryWrapper<>();
        qw.eq(classroom.getBuildingId() != null, Classroom::getBuildingId, classroom.getBuildingId());
        qw.like(StringUtils.isNotEmpty(classroom.getRoomNo()), Classroom::getRoomNo, classroom.getRoomNo());
        qw.orderByAsc(Classroom::getBuildingId).orderByAsc(Classroom::getRoomNo);
        List<Classroom> list = classroomService.list(qw);
        return getDataTable(list);
    }

    /** 详情 */
    @PreAuthorize("@ss.hasPermi('exam:classroom:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id)
    {
        return success(classroomService.getById(id));
    }

    /** 新增 */
    @PreAuthorize("@ss.hasPermi('exam:classroom:add')")
    @Log(title = "教室", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody Classroom classroom)
    {
        classroom.setCreateTime(new Date());
        return toAjax(classroomService.save(classroom));
    }

    /** 修改 */
    @PreAuthorize("@ss.hasPermi('exam:classroom:edit')")
    @Log(title = "教室", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody Classroom classroom)
    {
        return toAjax(classroomService.updateById(classroom));
    }

    /** 删除：教室下还有考场时拒绝，避免留下孤儿数据 */
    @PreAuthorize("@ss.hasPermi('exam:classroom:remove')")
    @Log(title = "教室", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        for (Long id : ids)
        {
            long examRoomCount = examRoomService.count(
                    new LambdaQueryWrapper<ExamRoom>().eq(ExamRoom::getClassroomId, id));
            if (examRoomCount > 0)
            {
                return error("教室 " + id + " 下还有考场，不能删除");
            }
        }
        return toAjax(classroomService.removeByIds(Arrays.asList(ids)));
    }
}
