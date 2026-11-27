package com.ruoyi.system.domain;

import java.util.Date;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.ruoyi.common.annotation.Excel;

/**
 * 楼栋对象 building
 *
 * 注意：不继承 BaseEntity。若依的 BaseEntity 带 createBy/updateBy/updateTime 等字段，
 * 而 building 表只有 create_time，继承后 MyBatis-Plus 会按字段名生成不存在的列，直接报错。
 *
 * @author exam
 */
@TableName("building")
public class Building
{
    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 楼栋名称 */
    @Excel(name = "楼栋名称")
    private String name;

    /** 校区 */
    @Excel(name = "校区")
    private String campus;

    /** 备注 */
    @Excel(name = "备注")
    private String remark;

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

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public String getCampus()
    {
        return campus;
    }

    public void setCampus(String campus)
    {
        this.campus = campus;
    }

    public String getRemark()
    {
        return remark;
    }

    public void setRemark(String remark)
    {
        this.remark = remark;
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
