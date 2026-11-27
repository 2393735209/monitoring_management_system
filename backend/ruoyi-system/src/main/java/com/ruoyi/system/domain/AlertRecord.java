package com.ruoyi.system.domain;

import java.util.Date;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * 异常记录对象 alert_record
 *
 * alertType 五个值：OFFLINE 设备离线（系统自动）、SIGNAL 画面异常、
 * TALK 交头接耳、LEAVE 离座走动、OTHER 其他（后四个由巡考员人工上报）。
 * 系统不做任何自动的行为识别。
 *
 * @author exam
 */
@TableName("alert_record")
public class AlertRecord
{
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 考场 */
    private Long examRoomId;

    /** 摄像头，可空 */
    private Long cameraId;

    /** 关联考试场次，可空 */
    private Long sessionId;

    /** 异常类型 */
    private String alertType;

    /** 危险程度：HIGH 高危 / SUSPECT 疑似 / LOW 小概率，人工上报时必填 */
    private String severity;

    /** 异常发生时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date alertTime;

    /** 备注 */
    private String description;

    /** 截图相对路径，可为空 */
    private String snapshotPath;

    /**
     * 前端打开弹窗时截好的那一帧（base64，带 data:image 前缀）。
     * 只用于提交，不入库；为空时后端会现截一张兜底。
     */
    @TableField(exist = false)
    private String snapshotBase64;

    /** 处理状态：0未处理 1已处理 */
    private Integer status;

    /** 处理人 */
    private String handler;

    /** 处理时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date handleTime;

    public Long getId()
    {
        return id;
    }

    public void setId(Long id)
    {
        this.id = id;
    }

    public Long getExamRoomId()
    {
        return examRoomId;
    }

    public void setExamRoomId(Long examRoomId)
    {
        this.examRoomId = examRoomId;
    }

    public Long getCameraId()
    {
        return cameraId;
    }

    public void setCameraId(Long cameraId)
    {
        this.cameraId = cameraId;
    }

    public Long getSessionId()
    {
        return sessionId;
    }

    public void setSessionId(Long sessionId)
    {
        this.sessionId = sessionId;
    }

    public String getAlertType()
    {
        return alertType;
    }

    public void setAlertType(String alertType)
    {
        this.alertType = alertType;
    }

    public String getSeverity()
    {
        return severity;
    }

    public void setSeverity(String severity)
    {
        this.severity = severity;
    }

    public Date getAlertTime()
    {
        return alertTime;
    }

    public void setAlertTime(Date alertTime)
    {
        this.alertTime = alertTime;
    }

    public String getDescription()
    {
        return description;
    }

    public void setDescription(String description)
    {
        this.description = description;
    }

    public String getSnapshotPath()
    {
        return snapshotPath;
    }

    public void setSnapshotPath(String snapshotPath)
    {
        this.snapshotPath = snapshotPath;
    }

    public String getSnapshotBase64()
    {
        return snapshotBase64;
    }

    public void setSnapshotBase64(String snapshotBase64)
    {
        this.snapshotBase64 = snapshotBase64;
    }

    public Integer getStatus()
    {
        return status;
    }

    public void setStatus(Integer status)
    {
        this.status = status;
    }

    public String getHandler()
    {
        return handler;
    }

    public void setHandler(String handler)
    {
        this.handler = handler;
    }

    public Date getHandleTime()
    {
        return handleTime;
    }

    public void setHandleTime(Date handleTime)
    {
        this.handleTime = handleTime;
    }
}
