package com.ruoyi.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.ruoyi.system.domain.Building;

/**
 * 楼栋 Mapper
 *
 * 继承 BaseMapper 后，单表增删改查的方法全部自带，不需要写 XML。
 * 被 ApplicationConfig 上的 @MapperScan("com.ruoyi.**.mapper") 自动扫到。
 *
 * @author exam
 */
public interface BuildingMapper extends BaseMapper<Building>
{
}
