package com.ruoyi.system.service.impl;

import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.system.domain.AlertRecord;
import com.ruoyi.system.mapper.AlertRecordMapper;
import com.ruoyi.system.service.IAlertRecordService;

/**
 * 异常记录 Service 实现
 *
 * @author exam
 */
@Service
public class AlertRecordServiceImpl extends ServiceImpl<AlertRecordMapper, AlertRecord> implements IAlertRecordService
{
}
