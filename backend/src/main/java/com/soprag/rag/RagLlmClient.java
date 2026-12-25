package com.soprag.rag;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * ChatModel 来自自动配置，用户配置类上的 ConditionalOnBean 经常判定过早。
 * 这里在容器就绪后按需创建 ChatClient。
 */
@Slf4j
@Component
public class RagLlmClient {

    private final ChatClient chatClient;

    public RagLlmClient(ObjectProvider<ChatModel> chatModelProvider) {
        ChatModel chatModel = chatModelProvider.getIfAvailable();
        this.chatClient = chatModel == null ? null : ChatClient.builder(chatModel).build();
        if (this.chatClient == null) {
            log.warn("未找到 ChatModel，评估和生成将回退到检索分数与原文摘录");
        } else {
            log.info("对话模型已接入: {}", chatModel.getClass().getSimpleName());
        }
    }

    public boolean available() {
        return chatClient != null;
    }

    public ChatClient client() {
        return chatClient;
    }
}
