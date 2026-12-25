package com.soprag.model.vo.chat;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

@Data
public class ChatSessionVO implements Serializable {

    private String sessionId;

    private String title;

    private Date updateTime;

    private static final long serialVersionUID = 1L;
}
