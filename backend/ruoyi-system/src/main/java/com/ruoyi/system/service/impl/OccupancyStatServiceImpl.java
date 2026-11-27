package com.ruoyi.system.service.impl;

import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.system.domain.OccupancyStat;
import com.ruoyi.system.mapper.OccupancyStatMapper;
import com.ruoyi.system.service.IOccupancyStatService;

/**
 * 在座统计 Service 实现
 *
 * @author exam
 */
@Service
public class OccupancyStatServiceImpl extends ServiceImpl<OccupancyStatMapper, OccupancyStat> implements IOccupancyStatService
{
}
