package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@TableName("document")
@Data
public class Document implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("\"fileName\"")
    private String fileName;

    @TableField("\"fileType\"")
    private String fileType;

    @TableField("\"fileSize\"")
    private Long fileSize;

    @TableField("\"documentCode\"")
    private String documentCode;

    private String title;

    private String version;

    @TableField("\"pageCount\"")
    private Integer pageCount;

    private Integer scanned;

    @TableField("\"ocrUsed\"")
    private Integer ocrUsed;

    @TableField("\"skippedImageCount\"")
    private Integer skippedImageCount;

    @TableField("\"blockCount\"")
    private Integer blockCount;

    private String metadata;

    private String warnings;

    @TableField("\"plainText\"")
    private String plainText;

    @TableField("\"vectorStatus\"")
    private String vectorStatus;

    @TableField("\"chunkCount\"")
    private Integer chunkCount;

    @TableField("\"vectorizedAt\"")
    private Date vectorizedAt;

    @TableField("\"fileHash\"")
    private String fileHash;

    @TableField("\"sourcePath\"")
    private String sourcePath;

    @TableField("\"updateMessage\"")
    private String updateMessage;

    @TableField("\"userId\"")
    private Long userId;

    @TableField("\"createTime\"")
    private Date createTime;

    @TableField("\"updateTime\"")
    private Date updateTime;

    @TableLogic
    @TableField("\"isDelete\"")
    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
