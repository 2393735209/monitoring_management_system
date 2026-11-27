package com.ruoyi.system.service.impl;

import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.system.domain.Building;
import com.ruoyi.system.mapper.BuildingMapper;
import com.ruoyi.system.service.IBuildingService;

/**
 * 楼栋 Service 实现
 *
 * @author exam
 */
@Service
public class BuildingServiceImpl extends ServiceImpl<BuildingMapper, Building> implements IBuildingService
{
}
