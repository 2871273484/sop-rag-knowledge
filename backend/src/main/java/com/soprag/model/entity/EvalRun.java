package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@TableName("eval_run")
@Data
public class EvalRun implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String status;

    private Integer total;

    private Integer finished;

    @TableField("\"hitCount\"")
    private Integer hitCount;

    @TableField("\"recallAt5\"")
    private Double recallAt5;

    @TableField("\"denseRecallAt5\"")
    private Double denseRecallAt5;

    @TableField("\"sparseRecallAt5\"")
    private Double sparseRecallAt5;

    @TableField("\"processRecall\"")
    private Double processRecall;

    @TableField("\"identifierRecall\"")
    private Double identifierRecall;

    @TableField("\"colloquialRecall\"")
    private Double colloquialRecall;

    @TableField("\"denseIdentifierRecall\"")
    private Double denseIdentifierRecall;

    @TableField("\"reportJson\"")
    private String reportJson;

    private String message;

    @TableField("\"createTime\"")
    private Date createTime;

    @TableField("\"finishTime\"")
    private Date finishTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
