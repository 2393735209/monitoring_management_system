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
import com.ruoyi.system.domain.Building;
import com.ruoyi.system.domain.Classroom;
import com.ruoyi.system.service.IBuildingService;
import com.ruoyi.system.service.IClassroomService;

/**
 * 楼栋管理
 *
 * 分页仍用若依的 startPage()（PageHelper），它对 MyBatis-Plus 的查询同样生效。
 *
 * @author exam
 */
@RestController
@RequestMapping("/exam/building")
public class BuildingController extends BaseController
{
    @Autowired
    private IBuildingService buildingService;

    @Autowired
    private IClassroomService classroomService;

    /** 列表（支持按名称、校区模糊查询） */
    @PreAuthorize("@ss.hasPermi('exam:building:list')")
    @GetMapping("/list")
    public TableDataInfo list(Building building)
    {
        startPage();
        LambdaQueryWrapper<Building> qw = new LambdaQueryWrapper<>();
        qw.like(StringUtils.isNotEmpty(building.getName()), Building::getName, building.getName());
        qw.like(StringUtils.isNotEmpty(building.getCampus()), Building::getCampus, building.getCampus());
        qw.orderByAsc(Building::getId);
        List<Building> list = buildingService.list(qw);
        return getDataTable(list);
    }

    /** 详情 */
    @PreAuthorize("@ss.hasPermi('exam:building:query')")
    @GetMapping("/{id}")
    public AjaxResult getInfo(@PathVariable Long id)
    {
        return success(buildingService.getById(id));
    }

    /** 新增 */
    @PreAuthorize("@ss.hasPermi('exam:building:add')")
    @Log(title = "楼栋", businessType = BusinessType.INSERT)
    @PostMapping
    public AjaxResult add(@RequestBody Building building)
    {
        building.setCreateTime(new Date());
        return toAjax(buildingService.save(building));
    }

    /** 修改 */
    @PreAuthorize("@ss.hasPermi('exam:building:edit')")
    @Log(title = "楼栋", businessType = BusinessType.UPDATE)
    @PutMapping
    public AjaxResult edit(@RequestBody Building building)
    {
        return toAjax(buildingService.updateById(building));
    }

    /** 删除：楼栋下还有教室时拒绝，避免留下孤儿数据 */
    @PreAuthorize("@ss.hasPermi('exam:building:remove')")
    @Log(title = "楼栋", businessType = BusinessType.DELETE)
    @DeleteMapping("/{ids}")
    public AjaxResult remove(@PathVariable Long[] ids)
    {
        for (Long id : ids)
        {
            long classroomCount = classroomService.count(
                    new LambdaQueryWrapper<Classroom>().eq(Classroom::getBuildingId, id));
            if (classroomCount > 0)
            {
                return error("楼栋 " + id + " 下还有教室，不能删除");
            }
        }
        return toAjax(buildingService.removeByIds(Arrays.asList(ids)));
    }
}
