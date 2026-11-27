package com.ruoyi.web.controller.exam;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.ruoyi.common.core.controller.BaseController;
import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.core.page.TableDataInfo;
import com.ruoyi.common.utils.StringUtils;
import com.ruoyi.system.domain.ExamRoom;
import com.ruoyi.system.domain.OccupancyStat;
import com.ruoyi.system.service.IExamRoomService;
import com.ruoyi.system.service.IOccupancyStatService;

/**
 * 在座人数统计（只读）
 *
 * 数据由 Python 脚本写入，本类只提供查询：
 * - /stat/occupancy       历史数据，也当调试入口用（浏览器直接打开能看到脚本有没有在写库）
 * - /stat/occupancy/latest 每个启用药考场的最新一条，大屏用
 *
 * @author exam
 */
@RestController
@RequestMapping("/stat/occupancy")
public class OccupancyStatController extends BaseController
{
    @Autowired
    private IOccupancyStatService occupancyStatService;

    @Autowired
    private IExamRoomService examRoomService;

    /** 历史数据，按考场与日期筛选 */
    @PreAuthorize("@ss.hasPermi('stat:occupancy:list')")
    @GetMapping
    public TableDataInfo list(OccupancyStat query,
            @RequestParam(required = false) String startDate,
            @RequestParam(required = false) String endDate)
    {
        startPage();
        LambdaQueryWrapper<OccupancyStat> qw = new LambdaQueryWrapper<>();
        qw.eq(query.getExamRoomId() != null, OccupancyStat::getExamRoomId, query.getExamRoomId());
        if (StringUtils.isNotEmpty(startDate))
        {
            qw.ge(OccupancyStat::getStatTime, Timestamp.valueOf(startDate + " 00:00:00"));
        }
        if (StringUtils.isNotEmpty(endDate))
        {
            qw.le(OccupancyStat::getStatTime, Timestamp.valueOf(endDate + " 23:59:59"));
        }
        qw.orderByDesc(OccupancyStat::getStatTime);
        List<OccupancyStat> list = occupancyStatService.list(qw);
        return getDataTable(list);
    }

    /** 每个启用药考场的最新一条，供大屏显示「在座 28 / 30」 */
    @PreAuthorize("@ss.hasPermi('stat:occupancy:list')")
    @GetMapping("/latest")
    public AjaxResult latest()
    {
        List<ExamRoom> rooms = examRoomService.list(
                new LambdaQueryWrapper<ExamRoom>().eq(ExamRoom::getStatus, 1));
        List<OccupancyStat> result = new ArrayList<>();
        for (ExamRoom room : rooms)
        {
            OccupancyStat latest = occupancyStatService.getOne(
                    new LambdaQueryWrapper<OccupancyStat>()
                            .eq(OccupancyStat::getExamRoomId, room.getId())
                            .orderByDesc(OccupancyStat::getStatTime)
                            .last("limit 1"));
            if (latest != null)
            {
                result.add(latest);
            }
        }
        return success(result);
    }
}
