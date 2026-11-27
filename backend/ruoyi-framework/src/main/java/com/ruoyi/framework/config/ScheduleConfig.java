package com.ruoyi.framework.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 开启 Spring 的定时任务与异步支持
 *
 * 若依原本用 ruoyi-quartz 做定时任务，本项目已把该模块删掉，
 * 改用 Spring 自带的 @Scheduled（见 com.ruoyi.system.task.CameraStatusTask）和 @Async
 * （见录制停止：收卷时要停多路并等封口，不能阻塞阶段切换请求）。
 *
 * @author exam
 */
@Configuration
@EnableScheduling
@EnableAsync
public class ScheduleConfig
{
}
