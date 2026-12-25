package com.soprag.rag;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.config.RagProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.Assert;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 活跃会话窗口存在 Redis。每次读写都会刷新 TTL，超时未操作自动清掉。
 */
@Slf4j
@Repository
public class RedisChatMemoryRepository implements ChatMemoryRepository {

    static final String KEY_PREFIX = "rag:chat:mem:";

    private static final String LEGACY_PREFIX = "rag:chat:";

    private final StringRedisTemplate stringRedisTemplate;

    private final ObjectMapper objectMapper;

    private final RagProperties ragProperties;

    public RedisChatMemoryRepository(
            StringRedisTemplate stringRedisTemplate,
            ObjectMapper objectMapper,
            RagProperties ragProperties
    ) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.objectMapper = objectMapper;
        this.ragProperties = ragProperties;
    }

    @Override
    public List<String> findConversationIds() {
        List<String> ids = new ArrayList<>();
        ScanOptions options = ScanOptions.scanOptions().match(KEY_PREFIX + "*").count(200).build();
        try (Cursor<String> cursor = stringRedisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                String key = cursor.next();
                if (key != null && key.startsWith(KEY_PREFIX)) {
                    ids.add(key.substring(KEY_PREFIX.length()));
                }
            }
        } catch (Exception e) {
            log.warn("扫描 Redis 会话失败: {}", e.getMessage());
        }
        return ids;
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        Assert.hasText(conversationId, "conversationId cannot be null or empty");
        try {
            String json = stringRedisTemplate.opsForValue().get(key(conversationId));
            if (json == null || json.isBlank()) {
                json = migrateLegacy(conversationId);
            }
            if (json == null || json.isBlank()) {
                return List.of();
            }
            touch(conversationId);
            return decode(json);
        } catch (Exception e) {
            log.warn("读取 Redis 会话失败: {}", e.getMessage());
            return List.of();
        }
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        Assert.hasText(conversationId, "conversationId cannot be null or empty");
        Assert.notNull(messages, "messages cannot be null");
        Assert.noNullElements(messages, "messages cannot contain null elements");
        try {
            stringRedisTemplate.opsForValue().set(key(conversationId), encode(messages), ttl());
            stringRedisTemplate.delete(legacyKey(conversationId));
        } catch (Exception e) {
            log.warn("写入 Redis 会话失败: {}", e.getMessage());
        }
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        Assert.hasText(conversationId, "conversationId cannot be null or empty");
        try {
            stringRedisTemplate.delete(key(conversationId));
            stringRedisTemplate.delete(legacyKey(conversationId));
        } catch (Exception e) {
            log.warn("删除 Redis 会话失败: {}", e.getMessage());
        }
    }

    private String migrateLegacy(String conversationId) {
        String legacy = stringRedisTemplate.opsForValue().get(legacyKey(conversationId));
        if (legacy == null || legacy.isBlank()) {
            return null;
        }
        try {
            List<Map<String, String>> old = objectMapper.readValue(legacy, new TypeReference<>() {
            });
            List<Message> messages = new ArrayList<>();
            for (Map<String, String> item : old) {
                String role = item.getOrDefault("role", "");
                String content = item.getOrDefault("content", "");
                if ("assistant".equalsIgnoreCase(role)) {
                    messages.add(new AssistantMessage(content));
                } else {
                    messages.add(new UserMessage(content));
                }
            }
            saveAll(conversationId, messages);
            return encode(messages);
        } catch (Exception e) {
            log.warn("迁移旧会话缓存失败: {}", e.getMessage());
            return null;
        }
    }

    private void touch(String conversationId) {
        stringRedisTemplate.expire(key(conversationId), ttl());
    }

    private Duration ttl() {
        return Duration.ofSeconds(Math.max(ragProperties.getMemoryTtlSeconds(), 60));
    }

    private String encode(List<Message> messages) throws Exception {
        List<Map<String, String>> payload = new ArrayList<>();
        for (Message message : messages) {
            Map<String, String> item = new LinkedHashMap<>();
            MessageType type = message.getMessageType();
            item.put("type", type == null ? MessageType.USER.getValue() : type.getValue());
            item.put("text", message.getText() == null ? "" : message.getText());
            payload.add(item);
        }
        return objectMapper.writeValueAsString(payload);
    }

    private List<Message> decode(String json) throws Exception {
        List<Map<String, String>> payload = objectMapper.readValue(json, new TypeReference<>() {
        });
        List<Message> messages = new ArrayList<>();
        for (Map<String, String> item : payload) {
            String type = item.getOrDefault("type", MessageType.USER.getValue());
            String text = item.getOrDefault("text", item.getOrDefault("content", ""));
            if (MessageType.ASSISTANT.getValue().equalsIgnoreCase(type) || "assistant".equalsIgnoreCase(type)) {
                messages.add(new AssistantMessage(text));
            } else {
                messages.add(new UserMessage(text));
            }
        }
        return messages;
    }

    private String key(String conversationId) {
        return KEY_PREFIX + conversationId;
    }

    private String legacyKey(String conversationId) {
        return LEGACY_PREFIX + conversationId;
    }
}
