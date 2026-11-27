package com.ruoyi.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.ruoyi.system.domain.Camera;
import com.ruoyi.system.domain.RecordSession;

/**
 * 录制会话 Service 接口
 *
 * 录制流程本身放在 Service 里，因为有两个入口要共用：
 * 监控页手动点按钮、考试场次切换阶段时自动触发。
 *
 * @author exam
 */
public interface IRecordSessionService extends IService<RecordSession>
{
    /**
     * 开始录制单个摄像头。
     * 已经在录、或 ZLM 开录失败，返回 null。
     */
    RecordSession startRecording(Camera camera);

    /**
     * 停止录制：让 ZLM 停录 → 等封口 → 搬运到归档 → 抽缩略图 → 更新记录。
     * 找不到封口文件时状态仍置 COMPLETED，只是 filePath 为空。
     */
    RecordSession stopRecording(RecordSession record, Camera camera);

    /** 某考场全部摄像头开始录制（阶段切到「考试中」时调用），单个失败不影响其他 */
    void startRecordingForRoom(Long examRoomId);

    /** 某考场全部录制中的记录停止录制（阶段切到「收卷」时调用），异步执行不阻塞切阶段 */
    void stopRecordingForRoom(Long examRoomId);
}
