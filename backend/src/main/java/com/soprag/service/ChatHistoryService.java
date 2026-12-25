package com.soprag.service;

import com.soprag.model.vo.chat.ChatHistoryVO;
import com.soprag.model.vo.chat.ChatSessionVO;
import org.springframework.ai.chat.messages.Message;

import java.util.List;

public interface ChatHistoryService {

    void persistTurn(String sessionId, Long userId, String question, String answer, String route);

    void persistTurnAsync(String sessionId, Long userId, String question, String answer, String route);

    List<ChatSessionVO> listSessions(Long userId, int limit);

    ChatHistoryVO loadHistory(Long userId, String sessionId);

    List<Message> loadWindowMessages(String sessionId, int maxMessages);

    Long findOwner(String sessionId);
}
