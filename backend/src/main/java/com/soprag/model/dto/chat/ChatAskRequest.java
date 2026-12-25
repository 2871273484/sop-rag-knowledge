package com.soprag.model.dto.chat;

import lombok.Data;

import java.io.Serializable;

@Data
public class ChatAskRequest implements Serializable {

    private String question;

    private String sessionId;

    private static final long serialVersionUID = 1L;
}
