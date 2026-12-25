package com.soprag.rag;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.config.RagProperties;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ChatMemoryService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private RagProperties ragProperties;

    public String ensureSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return UUID.randomUUID().toString();
        }
        return sessionId.trim();
    }

    public List<Map<String, String>> load(String sessionId) {
        String json = stringRedisTemplate.opsForValue().get(key(sessionId));
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, String>>>() {
            });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public void append(String sessionId, String question, String answer) {
        List<Map<String, String>> history = load(sessionId);
        history.add(message("user", question));
        history.add(message("assistant", answer));
        int maxMessages = Math.max(ragProperties.getMemoryWindow(), 1) * 2;
        if (history.size() > maxMessages) {
            history = new ArrayList<>(history.subList(history.size() - maxMessages, history.size()));
        }
        try {
            stringRedisTemplate.opsForValue().set(
                    key(sessionId),
                    objectMapper.writeValueAsString(history),
                    Duration.ofSeconds(Math.max(ragProperties.getMemoryTtlSeconds(), 60))
            );
        } catch (Exception ignored) {
            // Redis 故障不影响当次问答
        }
    }

    public String historyText(String sessionId) {
        List<Map<String, String>> history = load(sessionId);
        if (history.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (Map<String, String> item : history) {
            builder.append(item.getOrDefault("role", "")).append("：")
                    .append(item.getOrDefault("content", "")).append('\n');
        }
        return builder.toString();
    }

    private Map<String, String> message(String role, String content) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("role", role);
        item.put("content", content == null ? "" : content);
        return item;
    }

    private String key(String sessionId) {
        return "rag:chat:" + sessionId;
    }
}
