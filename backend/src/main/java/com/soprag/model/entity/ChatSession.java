package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@TableName("chat_session")
@Data
public class ChatSession implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("\"sessionId\"")
    private String sessionId;

    @TableField("\"userId\"")
    private Long userId;

    private String title;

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
