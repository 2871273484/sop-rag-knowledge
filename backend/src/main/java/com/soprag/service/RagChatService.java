package com.soprag.service;

import com.soprag.model.vo.chat.ChatAnswerVO;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface RagChatService {

    ChatAnswerVO ask(String question, String sessionId, Long userId);

    SseEmitter stream(String question, String sessionId, Long userId);
}
