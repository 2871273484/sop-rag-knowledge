package com.soprag.rag;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.config.LangfuseProperties;
import io.micrometer.tracing.CurrentTraceContext;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;

@Slf4j
@Service
public class RagTraceService {

    private static final int MAX_ATTR = 32_000;

    private final ThreadLocal<ChatTrace> current = new ThreadLocal<>();

    @Resource
    private ObjectProvider<Tracer> tracerProvider;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private LangfuseProperties langfuseProperties;

    public ChatTrace startChat(String sessionId, Long userId, String question) {
        Tracer tracer = tracer();
        if (!enabled() || tracer == null) {
            ChatTrace noop = ChatTrace.noop();
            current.set(noop);
            return noop;
        }
        try {
            Span span = tracer.spanBuilder().setNoParent().name("chat").start();
            Tracer.SpanInScope scope = tracer.withSpan(span);
            tag(span, "langfuse.observation.type", "span");
            tag(span, "langfuse.trace.name", "sop-chat");
            tag(span, "langfuse.session.id", sessionId);
            if (userId != null) {
                tag(span, "langfuse.user.id", String.valueOf(userId));
            }
            tag(span, "langfuse.observation.input", clip(toJson(question)));
            ChatTrace trace = new ChatTrace(tracer, span, scope, span.context() == null ? null : span.context().traceId(), false);
            current.set(trace);
            return trace;
        } catch (Exception e) {
            log.warn("打开问答 Trace 失败，继续问答: {}", e.getMessage());
            ChatTrace noop = ChatTrace.noop();
            current.set(noop);
            return noop;
        }
    }

    public CurrentTraceContext.Scope restore(TraceContext context) {
        Tracer tracer = tracer();
        if (tracer == null || context == null || tracer.currentTraceContext() == null) {
            return null;
        }
        try {
            return tracer.currentTraceContext().maybeScope(context);
        } catch (Exception e) {
            log.debug("恢复 Trace 上下文失败: {}", e.getMessage());
            return null;
        }
    }

    public TraceContext currentContext() {
        Tracer tracer = tracer();
        if (tracer == null || tracer.currentTraceContext() == null) {
            return null;
        }
        return tracer.currentTraceContext().context();
    }

    public boolean active() {
        ChatTrace trace = current.get();
        return trace != null && !trace.noop;
    }

    public String currentTraceId() {
        ChatTrace trace = current.get();
        return trace == null ? null : trace.traceId;
    }

    public String traceUrl(String traceId) {
        if (traceId == null || traceId.isBlank() || !enabled()) {
            return null;
        }
        String host = langfuseProperties.getHost() == null ? "http://localhost:3000" : langfuseProperties.getHost().replaceAll("/$", "");
        String projectId = langfuseProperties.getProjectId();
        if (projectId == null || projectId.isBlank() || "XXX".equals(projectId)) {
            return null;
        }
        return host + "/project/" + projectId + "/traces/" + traceId;
    }

    public <T> T observe(String name, String type, Object input, Callable<T> work) {
        if (!active()) {
            return callUnchecked(work);
        }
        Tracer tracer = tracer();
        if (tracer == null) {
            return callUnchecked(work);
        }
        Span span = null;
        Tracer.SpanInScope scope = null;
        try {
            span = tracer.nextSpan().name(name).start();
            scope = tracer.withSpan(span);
            tag(span, "langfuse.observation.type", type);
            propagate(span);
            if (input != null) {
                tag(span, "langfuse.observation.input", clip(toJson(input)));
            }
            T result = work.call();
            if (result != null) {
                tag(span, "langfuse.observation.output", clip(toJson(result)));
            }
            return result;
        } catch (RuntimeException e) {
            if (span != null) {
                span.error(e);
            }
            throw e;
        } catch (Exception e) {
            if (span != null) {
                span.error(e);
            }
            throw new IllegalStateException(e);
        } finally {
            closeQuietly(scope);
            endQuietly(span);
        }
    }

    public void observe(String name, String type, Object input, Object output, Runnable work) {
        observe(name, type, input, () -> {
            work.run();
            return output;
        });
    }

    public LlmResult generation(String name, String system, String user, Callable<LlmResult> work) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("system", system == null ? "" : system);
        input.put("user", user == null ? "" : user);
        if (!active()) {
            return callUnchecked(work);
        }
        Tracer tracer = tracer();
        if (tracer == null) {
            return callUnchecked(work);
        }
        Span span = null;
        Tracer.SpanInScope scope = null;
        try {
            span = tracer.nextSpan().name(name).start();
            scope = tracer.withSpan(span);
            tag(span, "langfuse.observation.type", "generation");
            propagate(span);
            tag(span, "langfuse.observation.input", clip(toJson(input)));
            LlmResult result = work.call();
            if (result != null) {
                tag(span, "langfuse.observation.output", clip(toJson(result.getContent())));
                if (result.getModel() != null && !result.getModel().isBlank()) {
                    tag(span, "langfuse.observation.model.name", result.getModel());
                }
                if (result.hasUsage()) {
                    Map<String, Object> usage = new LinkedHashMap<>();
                    usage.put("input", result.getPromptTokens());
                    usage.put("output", result.getCompletionTokens());
                    usage.put("total", result.getTotalTokens());
                    tag(span, "langfuse.observation.usage_details", toJson(usage));
                }
            }
            return result;
        } catch (RuntimeException e) {
            if (span != null) {
                span.error(e);
            }
            throw e;
        } catch (Exception e) {
            if (span != null) {
                span.error(e);
            }
            throw new IllegalStateException(e);
        } finally {
            closeQuietly(scope);
            endQuietly(span);
        }
    }

    public void endChat(ChatTrace trace, String route, String answer) {
        if (trace == null) {
            current.remove();
            return;
        }
        try {
            if (!trace.noop && trace.span != null) {
                tag(trace.span, "langfuse.observation.output", clip(toJson(answer)));
                if (route != null) {
                    tag(trace.span, "langfuse.observation.metadata.route", route);
                    tag(trace.span, "langfuse.trace.metadata.route", route);
                }
            }
        } catch (Exception e) {
            log.debug("结束问答 Trace 失败: {}", e.getMessage());
        } finally {
            trace.close();
            current.remove();
        }
    }

    public void clear() {
        ChatTrace trace = current.get();
        if (trace != null) {
            trace.close();
        }
        current.remove();
    }

    private void propagate(Span span) {
        ChatTrace trace = current.get();
        if (trace == null || span == null) {
            return;
        }
        if (trace.sessionId != null) {
            tag(span, "langfuse.session.id", trace.sessionId);
        }
        if (trace.userId != null) {
            tag(span, "langfuse.user.id", String.valueOf(trace.userId));
        }
        tag(span, "langfuse.trace.name", "sop-chat");
    }

    public void bindIdentity(String sessionId, Long userId) {
        ChatTrace trace = current.get();
        if (trace == null || trace.noop) {
            return;
        }
        trace.sessionId = sessionId;
        trace.userId = userId;
        if (trace.span != null) {
            tag(trace.span, "langfuse.session.id", sessionId);
            if (userId != null) {
                tag(trace.span, "langfuse.user.id", String.valueOf(userId));
            }
        }
    }

    private boolean enabled() {
        return langfuseProperties != null && langfuseProperties.isEnabled();
    }

    private Tracer tracer() {
        try {
            return tracerProvider.getIfAvailable();
        } catch (Exception e) {
            return null;
        }
    }

    private void tag(Span span, String key, String value) {
        if (span == null || key == null || value == null) {
            return;
        }
        span.tag(key, value);
    }

    private String toJson(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof String text) {
            return text;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return String.valueOf(value);
        }
    }

    private String clip(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= MAX_ATTR ? value : value.substring(0, MAX_ATTR) + "…";
    }

    private <T> T callUnchecked(Callable<T> work) {
        try {
            return work.call();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void closeQuietly(Tracer.SpanInScope scope) {
        if (scope == null) {
            return;
        }
        try {
            scope.close();
        } catch (Exception ignored) {
            // 导出失败不影响问答
        }
    }

    private void endQuietly(Span span) {
        if (span == null) {
            return;
        }
        try {
            span.end();
        } catch (Exception ignored) {
            // 导出失败不影响问答
        }
    }

    public static class ChatTrace implements AutoCloseable {
        private final Tracer tracer;
        private final Span span;
        private final Tracer.SpanInScope scope;
        private final String traceId;
        private final boolean noop;
        private Tracer.SpanInScope extraScope;
        private String sessionId;
        private Long userId;

        private ChatTrace(Tracer tracer, Span span, Tracer.SpanInScope scope, String traceId, boolean noop) {
            this.tracer = tracer;
            this.span = span;
            this.scope = scope;
            this.traceId = traceId;
            this.noop = noop;
        }

        static ChatTrace noop() {
            return new ChatTrace(null, null, null, null, true);
        }

        public String traceId() {
            return traceId;
        }

        public TraceContext context() {
            return span == null ? null : span.context();
        }

        @Override
        public void close() {
            if (extraScope != null) {
                try {
                    extraScope.close();
                } catch (Exception ignored) {
                    // ignore
                }
            }
            if (scope != null) {
                try {
                    scope.close();
                } catch (Exception ignored) {
                    // ignore
                }
            }
            if (span != null) {
                try {
                    span.end();
                } catch (Exception ignored) {
                    // ignore
                }
            }
        }
    }

    public static class LlmResult {
        private final String content;
        private final String model;
        private final Integer promptTokens;
        private final Integer completionTokens;
        private final Integer totalTokens;

        public LlmResult(String content, String model, Integer promptTokens, Integer completionTokens, Integer totalTokens) {
            this.content = content;
            this.model = model;
            this.promptTokens = promptTokens;
            this.completionTokens = completionTokens;
            this.totalTokens = totalTokens;
        }

        public String getContent() {
            return content;
        }

        public String getModel() {
            return model;
        }

        public Integer getPromptTokens() {
            return promptTokens;
        }

        public Integer getCompletionTokens() {
            return completionTokens;
        }

        public Integer getTotalTokens() {
            return totalTokens;
        }

        public boolean hasUsage() {
            return promptTokens != null || completionTokens != null || totalTokens != null;
        }
    }
}
