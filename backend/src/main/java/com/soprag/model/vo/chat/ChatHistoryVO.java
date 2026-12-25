package com.soprag.model.vo.chat;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class ChatHistoryVO implements Serializable {

    private String sessionId;

    private String title;

    private List<ChatHistoryMessageVO> messages = new ArrayList<>();

    private static final long serialVersionUID = 1L;
}
