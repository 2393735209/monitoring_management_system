package com.ruoyi.system.service.impl;

import org.springframework.stereotype.Service;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.mapper.CameraMapper;
import com.ruoyi.system.service.ICameraService;

/**
 * 摄像头 Service 实现
 *
 * 与 ZLMediaKit 的交互（addStreamProxy / delStreamProxy）放在后续的 ZlmService 里，
 * 这里只做数据库读写。
 *
 * @author exam
 */
@Service
public class CameraServiceImpl extends ServiceImpl<CameraMapper, Camera> implements ICameraService
{
}
