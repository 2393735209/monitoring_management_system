package com.ruoyi.system.domain;

import java.util.Date;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.annotation.Excel;

/**
 * 考试场次对象 exam_session
 *
 * phase 取值固定为 PENDING / DISTRIBUTING / IN_PROGRESS / COLLECTING / FINISHED。
 * 本期 phase 只用于展示与录制归属，不参与任何告警过滤。
 *
 * @author exam
 */
@TableName("exam_session")
public class ExamSession
{
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属考场 */
    private Long examRoomId;

    /** 考试名称，如 2025年春季期末考试；多考场同一场考试用同名聚合 */
    @Excel(name = "考试名称")
    private String name;

    /** 考试科目 */
    @Excel(name = "考试科目")
    private String subject;

    /** 阶段 */
    @Excel(name = "阶段")
    private String phase;

    /** 阶段切换时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date phaseChangeTime;

    /** 计划开始时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date planStart;

    /** 计划结束时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date planEnd;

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

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public String getSubject()
    {
        return subject;
    }

    public void setSubject(String subject)
    {
        this.subject = subject;
    }

    public String getPhase()
    {
        return phase;
    }

    public void setPhase(String phase)
    {
        this.phase = phase;
    }

    public Date getPhaseChangeTime()
    {
        return phaseChangeTime;
    }

    public void setPhaseChangeTime(Date phaseChangeTime)
    {
        this.phaseChangeTime = phaseChangeTime;
    }

    public Date getPlanStart()
    {
        return planStart;
    }

    public void setPlanStart(Date planStart)
    {
        this.planStart = planStart;
    }

    public Date getPlanEnd()
    {
        return planEnd;
    }

    public void setPlanEnd(Date planEnd)
    {
        this.planEnd = planEnd;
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
