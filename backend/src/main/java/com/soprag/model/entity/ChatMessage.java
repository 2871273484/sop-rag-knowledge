package com.soprag.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@TableName("chat_message")
@Data
public class ChatMessage implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField("\"sessionId\"")
    private String sessionId;

    @TableField("\"userId\"")
    private Long userId;

    private String role;

    private String content;

    private String route;

    @TableField("\"traceId\"")
    private String traceId;

    @TableField("\"createTime\"")
    private Date createTime;

    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}
