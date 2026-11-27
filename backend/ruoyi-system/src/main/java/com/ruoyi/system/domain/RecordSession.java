package com.ruoyi.system.domain;

import java.util.Date;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * 录制会话对象 record_session
 *
 * 两条铁律：
 * 1. 录制中的 durationSec 不存库，由 Controller 用 now - startTime 实时算，只在停止时写一次；
 * 2. filePath 只存相对路径，根目录在配置 record.root-path 里。
 *
 * @author exam
 */
@TableName("record_session")
public class RecordSession
{
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 摄像头 */
    private Long cameraId;

    /** 冗余考场，便于按考场查询 */
    private Long examRoomId;

    /** 关联考试场次，可空 */
    private Long sessionId;

    /** 录制开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date startTime;

    /** 结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date endTime;

    /** 时长秒数，仅停止时写入 */
    private Integer durationSec;

    /** 录像相对路径 */
    private String filePath;

    /** 缩略图相对路径 */
    private String thumbPath;

    /** 文件大小，停止时写入 */
    private Long fileSize;

    /** 状态：RECORDING / COMPLETED */
    private String status;

    /** 触发方式：MANUAL / SCHEDULE */
    private String triggerType;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getCameraId()
    {
        return cameraId;
    }

    public void setCameraId(Long cameraId)
    {
        this.cameraId = cameraId;
    }

    public Long getExamRoomId()
    {
        return examRoomId;
    }

    public void setExamRoomId(Long examRoomId)
    {
        this.examRoomId = examRoomId;
    }

    public Long getSessionId()
    {
        return sessionId;
    }

    public void setSessionId(Long sessionId)
    {
        this.sessionId = sessionId;
    }

    public Date getStartTime()
    {
        return startTime;
    }

    public void setStartTime(Date startTime)
    {
        this.startTime = startTime;
    }

    public Date getEndTime()
    {
        return endTime;
    }

    public void setEndTime(Date endTime)
    {
        this.endTime = endTime;
    }

    public Integer getDurationSec()
    {
        return durationSec;
    }

    public void setDurationSec(Integer durationSec)
    {
        this.durationSec = durationSec;
    }

    public String getFilePath()
    {
        return filePath;
    }

    public void setFilePath(String filePath)
    {
        this.filePath = filePath;
    }

    public String getThumbPath()
    {
        return thumbPath;
    }

    public void setThumbPath(String thumbPath)
    {
        this.thumbPath = thumbPath;
    }

    public Long getFileSize()
    {
        return fileSize;
    }

    public void setFileSize(Long fileSize)
    {
        this.fileSize = fileSize;
    }

    public String getStatus()
    {
        return status;
    }

    public void setStatus(String status)
    {
        this.status = status;
    }

    public String getTriggerType()
    {
        return triggerType;
    }

    public void setTriggerType(String triggerType)
    {
        this.triggerType = triggerType;
    }
}
