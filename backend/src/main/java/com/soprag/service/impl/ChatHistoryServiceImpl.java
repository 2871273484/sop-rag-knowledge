package com.soprag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.soprag.mapper.ChatMessageMapper;
import com.soprag.mapper.ChatSessionMapper;
import com.soprag.model.entity.ChatMessage;
import com.soprag.model.entity.ChatSession;
import com.soprag.model.vo.chat.ChatHistoryMessageVO;
import com.soprag.model.vo.chat.ChatHistoryVO;
import com.soprag.model.vo.chat.ChatSessionVO;
import com.soprag.rag.RagTraceService;
import com.soprag.service.ChatHistoryService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

@Slf4j
@Service
public class ChatHistoryServiceImpl implements ChatHistoryService {

    @Resource
    private ChatSessionMapper chatSessionMapper;

    @Resource
    private ChatMessageMapper chatMessageMapper;

    @Resource
    private RagTraceService ragTraceService;

    @Override
    @Async("chatPersistExecutor")
    @Transactional(rollbackFor = Exception.class)
    public void persistTurnAsync(String sessionId, Long userId, String question, String answer, String route) {
        persistTurnAsync(sessionId, userId, question, answer, route, null);
    }

    @Override
    @Async("chatPersistExecutor")
    @Transactional(rollbackFor = Exception.class)
    public void persistTurnAsync(String sessionId, Long userId, String question, String answer, String route, String traceId) {
        try {
            persistTurn(sessionId, userId, question, answer, route, traceId);
        } catch (Exception e) {
            log.warn("异步写入对话历史失败: {}", e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void persistTurn(String sessionId, Long userId, String question, String answer, String route) {
        persistTurn(sessionId, userId, question, answer, route, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void persistTurn(String sessionId, Long userId, String question, String answer, String route, String traceId) {
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        Date now = new Date();
        ChatSession session = findSession(sessionId);
        if (session == null) {
            session = new ChatSession();
            session.setSessionId(sessionId);
            session.setUserId(userId);
            session.setTitle(clipTitle(question));
            session.setCreateTime(now);
            session.setUpdateTime(now);
            session.setIsDelete(0);
            chatSessionMapper.insert(session);
        } else {
            if (session.getUserId() == null && userId != null) {
                session.setUserId(userId);
            }
            if ((session.getTitle() == null || session.getTitle().isBlank()) && question != null) {
                session.setTitle(clipTitle(question));
            }
            session.setUpdateTime(now);
            chatSessionMapper.updateById(session);
        }
        insertMessage(sessionId, userId, "user", question, null, null, now);
        insertMessage(sessionId, userId, "assistant", answer, route, traceId, now);
    }

    @Override
    public List<ChatSessionVO> listSessions(Long userId, int limit) {
        int size = Math.min(Math.max(limit, 1), 50);
        LambdaQueryWrapper<ChatSession> wrapper = new LambdaQueryWrapper<ChatSession>()
                .eq(userId != null, ChatSession::getUserId, userId)
                .orderByDesc(ChatSession::getUpdateTime)
                .last("LIMIT " + size);
        List<ChatSession> sessions = chatSessionMapper.selectList(wrapper);
        List<ChatSessionVO> result = new ArrayList<>();
        for (ChatSession session : sessions) {
            ChatSessionVO vo = new ChatSessionVO();
            vo.setSessionId(session.getSessionId());
            vo.setTitle(session.getTitle());
            vo.setUpdateTime(session.getUpdateTime());
            result.add(vo);
        }
        return result;
    }

    @Override
    public ChatHistoryVO loadHistory(Long userId, String sessionId) {
        return loadHistory(userId, sessionId, false);
    }

    @Override
    public ChatHistoryVO loadHistory(Long userId, String sessionId, boolean includeTrace) {
        ChatHistoryVO vo = new ChatHistoryVO();
        vo.setSessionId(sessionId);
        if (sessionId == null || sessionId.isBlank()) {
            return vo;
        }
        ChatSession session = findSession(sessionId);
        if (session == null) {
            return vo;
        }
        if (userId != null && session.getUserId() != null && !userId.equals(session.getUserId())) {
            return vo;
        }
        vo.setTitle(session.getTitle());
        LambdaQueryWrapper<ChatMessage> wrapper = new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId)
                .orderByAsc(ChatMessage::getId);
        List<ChatMessage> rows = chatMessageMapper.selectList(wrapper);
        for (ChatMessage row : rows) {
            ChatHistoryMessageVO item = new ChatHistoryMessageVO();
            item.setRole(row.getRole());
            item.setContent(row.getContent());
            item.setRoute(row.getRoute());
            item.setCreateTime(row.getCreateTime());
            if (includeTrace && row.getTraceId() != null && !row.getTraceId().isBlank()) {
                item.setTraceId(row.getTraceId());
                item.setTraceUrl(ragTraceService.traceUrl(row.getTraceId()));
            }
            vo.getMessages().add(item);
        }
        return vo;
    }

    @Override
    public List<Message> loadWindowMessages(String sessionId, int maxMessages) {
        if (sessionId == null || sessionId.isBlank() || maxMessages <= 0) {
            return List.of();
        }
        LambdaQueryWrapper<ChatMessage> wrapper = new LambdaQueryWrapper<ChatMessage>()
                .eq(ChatMessage::getSessionId, sessionId)
                .orderByDesc(ChatMessage::getId)
                .last("LIMIT " + maxMessages);
        List<ChatMessage> rows = chatMessageMapper.selectList(wrapper);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        Collections.reverse(rows);
        List<Message> messages = new ArrayList<>();
        for (ChatMessage row : rows) {
            if ("assistant".equalsIgnoreCase(row.getRole())) {
                messages.add(new AssistantMessage(row.getContent() == null ? "" : row.getContent()));
            } else {
                messages.add(new UserMessage(row.getContent() == null ? "" : row.getContent()));
            }
        }
        return messages;
    }

    @Override
    public Long findOwner(String sessionId) {
        ChatSession session = findSession(sessionId);
        return session == null ? null : session.getUserId();
    }

    private ChatSession findSession(String sessionId) {
        return chatSessionMapper.selectOne(new LambdaQueryWrapper<ChatSession>()
                .eq(ChatSession::getSessionId, sessionId)
                .last("LIMIT 1"));
    }

    private void insertMessage(String sessionId, Long userId, String role, String content, String route, String traceId, Date now) {
        ChatMessage message = new ChatMessage();
        message.setSessionId(sessionId);
        message.setUserId(userId);
        message.setRole(role);
        message.setContent(content == null ? "" : content);
        message.setRoute(route);
        message.setTraceId(traceId);
        message.setCreateTime(now);
        chatMessageMapper.insert(message);
    }

    private String clipTitle(String question) {
        if (question == null) {
            return "未命名会话";
        }
        String compact = question.replace('\n', ' ').trim();
        if (compact.isEmpty()) {
            return "未命名会话";
        }
        return compact.length() <= 80 ? compact : compact.substring(0, 80);
    }
}
