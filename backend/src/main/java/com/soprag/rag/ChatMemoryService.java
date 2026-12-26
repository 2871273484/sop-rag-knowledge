package com.soprag.rag;

import com.soprag.config.RagProperties;
import com.soprag.service.ChatHistoryService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
public class ChatMemoryService {

    @Resource
    private ChatMemory chatMemory;

    @Resource
    private ChatHistoryService chatHistoryService;

    @Resource
    private RagProperties ragProperties;

    public String ensureSessionId(String sessionId, Long userId) {
        if (sessionId == null || sessionId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        String sid = sessionId.trim();
        Long owner = chatHistoryService.findOwner(sid);
        if (owner != null && userId != null && !owner.equals(userId)) {
            return UUID.randomUUID().toString();
        }
        return sid;
    }

    public String ensureSessionId(String sessionId) {
        return ensureSessionId(sessionId, null);
    }

    public void restoreIfNeeded(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        try {
            List<Message> live = chatMemory.get(sessionId);
            if (live != null && !live.isEmpty()) {
                return;
            }
            List<Message> archived = chatHistoryService.loadWindowMessages(sessionId, maxMessages());
            if (archived.isEmpty()) {
                return;
            }
            chatMemory.add(sessionId, archived);
        } catch (Exception e) {
            log.warn("从 PostgreSQL 回填会话窗口失败: {}", e.getMessage());
        }
    }

    public void append(String sessionId, Long userId, String question, String answer, String route) {
        restoreIfNeeded(sessionId);
        try {
            chatMemory.add(sessionId, List.of(
                    new UserMessage(question == null ? "" : question),
                    new AssistantMessage(answer == null ? "" : answer)
            ));
        } catch (Exception e) {
            log.warn("写入对话窗口失败: {}", e.getMessage());
        }
        chatHistoryService.persistTurnAsync(sessionId, userId, question, answer, route);
    }

    public void append(String sessionId, Long userId, String question, String answer, String route, String traceId) {
        restoreIfNeeded(sessionId);
        try {
            chatMemory.add(sessionId, List.of(
                    new UserMessage(question == null ? "" : question),
                    new AssistantMessage(answer == null ? "" : answer)
            ));
        } catch (Exception e) {
            log.warn("写入对话窗口失败: {}", e.getMessage());
        }
        chatHistoryService.persistTurnAsync(sessionId, userId, question, answer, route, traceId);
    }

    public void append(String sessionId, String question, String answer) {
        append(sessionId, null, question, answer, null);
    }

    public String historyText(String sessionId) {
        restoreIfNeeded(sessionId);
        List<Message> history;
        try {
            history = chatMemory.get(sessionId);
        } catch (Exception e) {
            log.warn("读取对话窗口失败: {}", e.getMessage());
            history = chatHistoryService.loadWindowMessages(sessionId, maxMessages());
        }
        if (history == null || history.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (Message message : history) {
            String role = message.getMessageType() == MessageType.ASSISTANT ? "assistant" : "user";
            builder.append(role).append("：")
                    .append(message.getText() == null ? "" : message.getText())
                    .append('\n');
        }
        return builder.toString();
    }

    public void clearLive(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        try {
            chatMemory.clear(sessionId);
        } catch (Exception e) {
            log.warn("清理对话窗口失败: {}", e.getMessage());
        }
    }

    public int maxMessages() {
        return Math.max(ragProperties.getMemoryWindow(), 1) * 2;
    }
}
