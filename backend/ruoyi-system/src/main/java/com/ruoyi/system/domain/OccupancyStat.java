package com.ruoyi.system.domain;

import java.math.BigDecimal;
import java.util.Date;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;

/**
 * 在座统计对象 occupancy_stat
 *
 * 数据由 Python 脚本（yolo11n）写入，Java 侧只读，不提供新增接口。
 * seatCount 是写入时的快照，取自 exam_room.seat_count；
 * occupancyRate = personCount / seatCount * 100。
 *
 * @author exam
 */
@TableName("occupancy_stat")
public class OccupancyStat
{
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 考场 */
    private Long examRoomId;

    /** 关联场次，可空 */
    private Long sessionId;

    /** 统计时刻 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date statTime;

    /** 检测到的人数 */
    private Integer personCount;

    /** 座位总数快照 */
    private Integer seatCount;

    /** 在座率百分比 */
    private BigDecimal occupancyRate;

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

    public Long getSessionId()
    {
        return sessionId;
    }

    public void setSessionId(Long sessionId)
    {
        this.sessionId = sessionId;
    }

    public Date getStatTime()
    {
        return statTime;
    }

    public void setStatTime(Date statTime)
    {
        this.statTime = statTime;
    }

    public Integer getPersonCount()
    {
        return personCount;
    }

    public void setPersonCount(Integer personCount)
    {
        this.personCount = personCount;
    }

    public Integer getSeatCount()
    {
        return seatCount;
    }

    public void setSeatCount(Integer seatCount)
    {
        this.seatCount = seatCount;
    }

    public BigDecimal getOccupancyRate()
    {
        return occupancyRate;
    }

    public void setOccupancyRate(BigDecimal occupancyRate)
    {
        this.occupancyRate = occupancyRate;
    }
}
