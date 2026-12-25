package com.soprag.rag;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatMemoryWindowTest {

    @Test
    void keepsLastTenRounds() {
        ChatMemory memory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(20)
                .build();
        String conversationId = "session-1";
        for (int i = 1; i <= 12; i++) {
            memory.add(conversationId, List.of(
                    new UserMessage("问" + i),
                    new AssistantMessage("答" + i)
            ));
        }
        List<Message> window = memory.get(conversationId);
        assertEquals(20, window.size());
        assertEquals("问3", window.getFirst().getText());
        assertEquals("答12", window.getLast().getText());
        assertTrue(window.stream().noneMatch(item -> "问1".equals(item.getText()) || "问2".equals(item.getText())));
    }
}
