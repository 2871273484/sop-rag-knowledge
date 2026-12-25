package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@TableName("document_update_log")
@Data
public class DocumentUpdateLog implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("\"documentId\"")
    private Long documentId;

    @TableField("\"documentCode\"")
    private String documentCode;

    @TableField("\"fileName\"")
    private String fileName;

    @TableField("\"oldVersion\"")
    private String oldVersion;

    @TableField("\"newVersion\"")
    private String newVersion;

    @TableField("\"fileHash\"")
    private String fileHash;

    private String action;

    private String status;

    private String message;

    @TableField("\"createTime\"")
    private Date createTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
