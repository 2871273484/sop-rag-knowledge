package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@TableName("document_job_role")
@Data
public class DocumentJobRole implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("\"documentId\"")
    private Long documentId;

    @TableField("\"jobRole\"")
    private String jobRole;

    @TableField("\"createTime\"")
    private Date createTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
