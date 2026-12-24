package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@TableName("document_block")
@Data
public class DocumentBlock implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("\"documentId\"")
    private Long documentId;

    @TableField("\"sortNo\"")
    private Integer sortNo;

    private String type;

    private Integer level;

    @TableField("\"pageNo\"")
    private Integer pageNo;

    @TableField("\"sectionNo\"")
    private String sectionNo;

    private String text;

    private String cells;

    @TableLogic
    @TableField("\"isDelete\"")
    private Integer isDelete;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
