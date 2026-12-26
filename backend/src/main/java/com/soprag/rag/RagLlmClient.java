package com.soprag.rag;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * ChatModel 来自自动配置，用户配置类上的 ConditionalOnBean 经常判定过早。
 * 这里在容器就绪后按需创建 ChatClient。
 */
@Slf4j
@Component
public class RagLlmClient {

    private final ChatClient chatClient;

    @Resource
    private RagTraceService ragTraceService;

    @Value("${spring.ai.openai.chat.options.model:}")
    private String modelName;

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

    public String complete(String name, String system, String user) {
        if (!available()) {
            return null;
        }
        RagTraceService.LlmResult result = ragTraceService.generation(name, system, user, () -> call(system, user, null, null));
        return result == null ? null : result.getContent();
    }

    public String completeWithTools(String name, String system, String user, Object tools, Map<String, Object> toolContext) {
        if (!available()) {
            return null;
        }
        RagTraceService.LlmResult result = ragTraceService.generation(name, system, user, () -> call(system, user, tools, toolContext));
        return result == null ? null : result.getContent();
    }

    public String stream(String name, String system, String user, Consumer<String> onToken) {
        if (!available()) {
            return null;
        }
        RagTraceService.LlmResult result = ragTraceService.generation(name, system, user, () -> streamInternal(system, user, onToken));
        return result == null ? null : result.getContent();
    }

    private RagTraceService.LlmResult call(String system, String user, Object tools, Map<String, Object> toolContext) {
        ChatClient.ChatClientRequestSpec spec = chatClient.prompt().system(system).user(user);
        if (tools != null) {
            spec = spec.tools(tools);
        }
        if (toolContext != null) {
            spec = spec.toolContext(toolContext);
        }
        ChatResponse response = spec.call().chatResponse();
        return toResult(textOf(response), usageOf(response));
    }

    private RagTraceService.LlmResult streamInternal(String system, String user, Consumer<String> onToken) {
        StringBuilder builder = new StringBuilder();
        AtomicInteger promptTokens = new AtomicInteger(-1);
        AtomicInteger completionTokens = new AtomicInteger(-1);
        AtomicInteger totalTokens = new AtomicInteger(-1);
        AtomicReference<Usage> lastUsage = new AtomicReference<>();
        chatClient.prompt()
                .system(system)
                .user(user)
                .stream()
                .chatResponse()
                .toStream()
                .forEach(chunk -> {
                    String token = textOf(chunk);
                    if (token != null && !token.isEmpty()) {
                        builder.append(token);
                        if (onToken != null) {
                            onToken.accept(token);
                        }
                    }
                    Usage usage = usageOf(chunk);
                    if (usage != null) {
                        lastUsage.set(usage);
                        if (usage.getPromptTokens() != null) {
                            promptTokens.set(usage.getPromptTokens());
                        }
                        if (usage.getCompletionTokens() != null) {
                            completionTokens.set(Math.max(completionTokens.get(), usage.getCompletionTokens()));
                        }
                        if (usage.getTotalTokens() != null) {
                            totalTokens.set(usage.getTotalTokens());
                        }
                    }
                });
        Usage usage = lastUsage.get();
        Integer prompt = promptTokens.get() < 0 ? (usage == null ? null : usage.getPromptTokens()) : promptTokens.get();
        Integer completion = completionTokens.get() < 0 ? (usage == null ? null : usage.getCompletionTokens()) : completionTokens.get();
        Integer total = totalTokens.get() < 0 ? (usage == null ? null : usage.getTotalTokens()) : totalTokens.get();
        return new RagTraceService.LlmResult(builder.toString(), modelName, prompt, completion, total);
    }

    private RagTraceService.LlmResult toResult(String content, Usage usage) {
        Integer prompt = usage == null ? null : usage.getPromptTokens();
        Integer completion = usage == null ? null : usage.getCompletionTokens();
        Integer total = usage == null ? null : usage.getTotalTokens();
        return new RagTraceService.LlmResult(content, modelName, prompt, completion, total);
    }

    private Usage usageOf(ChatResponse response) {
        if (response == null || response.getMetadata() == null) {
            return null;
        }
        return response.getMetadata().getUsage();
    }

    private String textOf(ChatResponse response) {
        if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
            return "";
        }
        String text = response.getResult().getOutput().getText();
        return text == null ? "" : text;
    }
}
