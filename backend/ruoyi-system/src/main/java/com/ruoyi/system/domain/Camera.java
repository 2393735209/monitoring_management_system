package com.ruoyi.system.domain;

import java.util.Date;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.annotation.Excel;

/**
 * 摄像头对象 camera
 *
 * proxyKey 是 addStreamProxy 返回的句柄：为空表示该路流由外部直推（如 FFmpeg），
 * 有值表示是本系统让 ZLMediaKit 去拉的，删除设备时要用它调 delStreamProxy。
 *
 * @author exam
 */
@TableName("camera")
public class Camera
{
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属考场 */
    private Long examRoomId;

    /** 设备名称 */
    @Excel(name = "设备名称")
    private String deviceName;

    /** 视频源地址 */
    @Excel(name = "视频源地址")
    private String rtspUrl;

    /** ZLMediaKit 流名 */
    @Excel(name = "流名")
    private String streamId;

    /** addStreamProxy 返回的 key，可空 */
    private String proxyKey;

    /** 在线状态：0离线 1在线 */
    @Excel(name = "在线状态", readConverterExp = "0=离线,1=在线")
    private Integer onlineStatus;

    /** 创建时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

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

    public String getDeviceName()
    {
        return deviceName;
    }

    public void setDeviceName(String deviceName)
    {
        this.deviceName = deviceName;
    }

    public String getRtspUrl()
    {
        return rtspUrl;
    }

    public void setRtspUrl(String rtspUrl)
    {
        this.rtspUrl = rtspUrl;
    }

    public String getStreamId()
    {
        return streamId;
    }

    public void setStreamId(String streamId)
    {
        this.streamId = streamId;
    }

    public String getProxyKey()
    {
        return proxyKey;
    }

    public void setProxyKey(String proxyKey)
    {
        this.proxyKey = proxyKey;
    }

    public Integer getOnlineStatus()
    {
        return onlineStatus;
    }

    public void setOnlineStatus(Integer onlineStatus)
    {
        this.onlineStatus = onlineStatus;
    }

    public Date getCreateTime()
    {
        return createTime;
    }

    public void setCreateTime(Date createTime)
    {
        this.createTime = createTime;
    }
}
