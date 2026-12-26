package com.soprag.model.vo.chat;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
public class ChatHistoryMessageVO implements Serializable {

    private String role;

    private String content;

    private String route;

    private String traceId;

    private String traceUrl;

    private Date createTime;

    private static final long serialVersionUID = 1L;
}
