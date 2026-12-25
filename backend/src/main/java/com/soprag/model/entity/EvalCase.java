package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@TableName("eval_case")
@Data
public class EvalCase implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String code;

    private String question;

    private String category;

    private String source;

    @TableField("\"documentCode\"")
    private String documentCode;

    @TableField("\"sectionNo\"")
    private String sectionNo;

    @TableField("\"goldSnippet\"")
    private String goldSnippet;

    @TableField("\"mustContain\"")
    private String mustContain;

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
