package com.soprag.service.impl;

import com.soprag.common.ErrorCode;
import com.soprag.config.RagProperties;
import com.soprag.exception.BusinessException;
import com.soprag.model.entity.User;
import com.soprag.model.vo.chat.ChatAnswerVO;
import com.soprag.model.vo.chat.ChatCitationVO;
import com.soprag.model.vo.chat.ChatStepVO;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import com.soprag.rag.ChatMemoryService;
import com.soprag.rag.CitationSupport;
import com.soprag.rag.EvalResult;
import com.soprag.rag.FaqHit;
import com.soprag.rag.FaqTools;
import com.soprag.rag.RagJudgeService;
import com.soprag.rag.RagLlmClient;
import com.soprag.rag.RagToolContext;
import com.soprag.rag.RagTools;
import com.soprag.rag.RagTraceService;
import com.soprag.rag.RewriteResult;
import com.soprag.service.DocumentPermissionService;
import com.soprag.service.RagChatService;
import com.soprag.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
public class RagChatServiceImpl implements RagChatService {

    private final ExecutorService streamExecutor = Executors.newVirtualThreadPerTaskExecutor();

    @Resource
    private FaqTools faqTools;

    @Resource
    private RagJudgeService ragJudgeService;

    @Resource
    private ChatMemoryService chatMemoryService;

    @Resource
    private RagProperties ragProperties;

    @Resource
    private RagTools ragTools;

    @Resource
    private RagLlmClient ragLlmClient;

    @Resource
    private UserService userService;

    @Resource
    private DocumentPermissionService documentPermissionService;

    @Resource
    private RagTraceService ragTraceService;

    @Override
    public ChatAnswerVO ask(String question, String sessionId, Long userId) {
        return run(question, sessionId, userId, null);
    }

    @Override
    public SseEmitter stream(String question, String sessionId, Long userId) {
        SseEmitter emitter = new SseEmitter(300_000L);
        var traceContext = ragTraceService.currentContext();
        streamExecutor.execute(() -> {
            try (var ignored = ragTraceService.restore(traceContext)) {
                ChatAnswerVO answer = run(question, sessionId, userId, emitter);
                emitter.send(SseEmitter.event().name("cite").data(answer.getCitations()));
                emitter.send(SseEmitter.event().name("done").data(answer));
                emitter.complete();
            } catch (Exception e) {
                try {
                    emitter.send(SseEmitter.event().name("error")
                            .data(e.getMessage() == null ? "问答失败" : e.getMessage()));
                    emitter.complete();
                } catch (IOException ignored) {
                    emitter.completeWithError(e);
                }
            }
        });
        emitter.onTimeout(emitter::complete);
        return emitter;
    }

    private ChatAnswerVO run(String question, String sessionId, Long userId, SseEmitter emitter) {
        String normalized = question == null ? "" : question.trim();
        if (normalized.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请输入问题");
        }
        String sid = chatMemoryService.ensureSessionId(sessionId, userId);
        chatMemoryService.restoreIfNeeded(sid);
        ChatAnswerVO answer = new ChatAnswerVO();
        answer.setSessionId(sid);
        answer.setQuestion(normalized);

        User loginUser = userId == null ? null : userService.getById(userId);
        java.util.Set<String> allowedCodes = documentPermissionService.listVisibleDocumentCodes(loginUser);
        java.util.List<Long> allowedIds = documentPermissionService.listVisibleDocumentIds(loginUser);

        RagTraceService.ChatTrace trace = ragTraceService.startChat(sid, userId, normalized);
        ragTraceService.bindIdentity(sid, userId);
        try {
            FaqHit faqHit = ragTraceService.observe("faq", "retriever",
                    Map.of("question", normalized),
                    () -> faqTools.match(normalized, allowedCodes));
            if (faqHit != null) {
                addStep(answer, emitter, "faq", "FAQ 前置命中",
                        faqHit.getCode() + "，相似度 " + round(faqHit.getScore()) + "，直出标准答案，不走大模型");
                answer.setRoute("faq");
                answer.setFaqCode(faqHit.getCode());
                answer.setFaqScore(faqHit.getScore());
                answer.setAnswer(faqHit.getAnswer() + "\n来源：" + faqHit.getCode());
                attachTrace(answer, loginUser);
                chatMemoryService.append(sid, userId, normalized, answer.getAnswer(), answer.getRoute(), answer.getTraceId());
                emitAnswer(emitter, answer.getAnswer());
                hideTraceIfNeeded(answer, loginUser);
                return answer;
            }
            addStep(answer, emitter, "faq", "FAQ 未命中", "最高相似度低于 0.95，进入检索编排");

            RagToolContext.begin(normalized);
            RagToolContext.State state = RagToolContext.require();
            state.allowedDocumentIds = allowedIds;
            state.listener = step -> emitExistingStep(answer, emitter, step);
            try {
                ChatAnswerVO result = runRetrieveLoop(normalized, sid, userId, loginUser, answer, emitter);
                hideTraceIfNeeded(result, loginUser);
                return result;
            } finally {
                RagToolContext.clear();
            }
        } finally {
            ragTraceService.endChat(trace, answer.getRoute(), answer.getAnswer());
        }
    }

    private ChatAnswerVO runRetrieveLoop(String question, String sid, Long userId, User loginUser, ChatAnswerVO answer, SseEmitter emitter) {
        String history = chatMemoryService.historyText(sid);
        String standalone = ragTraceService.observe("memory", "span",
                Map.of("question", question, "history", history == null ? "" : history),
                () -> ragJudgeService.expandFollowUp(question, history));
        RagToolContext.State memoryState = RagToolContext.require();
        memoryState.history = history;
        memoryState.evalQuestion = standalone == null || standalone.isBlank() ? question : standalone;
        memoryState.currentQuery = memoryState.evalQuestion;
        if (history != null && !history.isBlank()) {
            addStep(answer, emitter, "memory", "对话记忆",
                    "已带上最近 " + ragProperties.getMemoryWindow() + " 轮会话。"
                            + (question.equals(memoryState.evalQuestion) ? "" : "追问已补全为「" + memoryState.evalQuestion + "」"));
        }
        if (ragLlmClient.available()) {
            addStep(answer, emitter, "agent", "工具编排", "ChatClient 已挂载检索、评估、改写三个工具，由模型自主调用");
            try {
                ragTraceService.observe("agent", "agent", Map.of("question", question, "resume", false), () -> {
                    runAgentTools(question, sid, false);
                    return "started";
                });
                if (!loopSettled()) {
                    addStep(answer, emitter, "agent", "工具编排继续", "模型尚未走完检索评估改写闭环，再给一轮工具调用");
                    ragTraceService.observe("agent", "agent", Map.of("question", question, "resume", true), () -> {
                        runAgentTools(question, sid, true);
                        return "resumed";
                    });
                }
            } catch (Exception e) {
                log.warn("ChatClient 工具编排失败: {}", e.getMessage());
                addStep(answer, emitter, "agent", "工具编排异常", e.getMessage() == null ? "模型工具调用失败" : e.getMessage());
            }
            completeMissingLoop(question, answer, emitter);
        } else {
            addStep(answer, emitter, "agent", "工具编排回退", "对话模型不可用，改走固定检索评估流程");
            runDeterministicLoop(question, answer, emitter);
        }

        RagToolContext.State state = RagToolContext.require();
        EvalResult evalResult = state.lastEval;
        List<RetrieveHitVO> hits = state.hits == null ? List.of() : state.hits;
        answer.setRewriteCount(state.rewriteCount);
        if (evalResult != null) {
            answer.setEvalPassed(evalResult.isPassed());
            answer.setRelevantCount(evalResult.getRelevantCount());
            answer.setEvalSummary(evalResult.getSummary());
            answer.setEvalItems(evalResult.getItems());
        }

        if (evalResult != null && evalResult.isPassed() && !hits.isEmpty()) {
            answer.setRoute("rag");
            answer.setRefused(false);
            String generated = generate(question, chatMemoryService.historyText(sid), hits, emitter);
            List<ChatCitationVO> citations = ragTraceService.observe("verify", "span",
                    Map.of("answer", generated, "hitCount", hits.size()),
                    () -> CitationSupport.bind(hits, generated));
            List<Integer> invalid = CitationSupport.invalidIndexes(generated, hits.size());
            answer.setCitations(citations);
            answer.setCitationWarning(CitationSupport.warning(generated, citations, invalid));
            answer.setAnswer(generated);
            addStep(answer, emitter, "generate", "答案生成", "已按检索片段组织回答，并完成引用溯源校验");
        } else {
            answer.setRoute("refuse");
            answer.setRefused(true);
            answer.setCitations(CitationSupport.bind(hits, ""));
            answer.setAnswer(ragJudgeService.refuseAnswer(hits));
            addStep(answer, emitter, "refuse", "拒答", "重试后仍不足，引导人工确认并返回已获取摘要");
            emitAnswer(emitter, answer.getAnswer());
        }
        attachTrace(answer, loginUser);
        chatMemoryService.append(sid, userId, question, answer.getAnswer(), answer.getRoute(), answer.getTraceId());
        return answer;
    }

    private void runAgentTools(String question, String sid, boolean resume) {
        RagToolContext.State state = RagToolContext.require();
        String history = chatMemoryService.historyText(sid);
        String instruction = resume
                ? """
                    最近对话：
                    %s
                    用户原问题：%s
                    补全后的检索问题：%s
                    当前查询：%s
                    已改写 %d 轮。请根据当前进度继续调用尚未完成的工具。
                    评估通过回复 EVAL_PASSED；改写用尽仍不足回复 EVAL_FAILED。
                    """.formatted(history == null ? "" : history, question,
                        state.evalQuestion == null ? question : state.evalQuestion,
                        state.currentQuery == null ? question : state.currentQuery, state.rewriteCount)
                : """
                    最近对话：
                    %s
                    用户原问题：%s
                    补全后的检索问题：%s
                    请按工具顺序完成检索编排。首轮检索请使用补全后的检索问题。
                    """.formatted(history == null ? "" : history, question,
                        state.evalQuestion == null ? question : state.evalQuestion);
        String content = ragLlmClient.completeWithTools(
                "agent",
                ragJudgeService.agentSystemPrompt(),
                instruction,
                ragTools,
                Map.of(RagToolContext.KEY, state)
        );
        log.info("ChatClient 工具编排结束: resume={}, toolInvoked={}, retrieveRound={}, rewriteCount={}, reply={}",
                resume, state.toolInvoked, state.retrieveRound, state.rewriteCount, abbreviate(content));
    }

    private boolean loopSettled() {
        RagToolContext.State state = RagToolContext.current();
        if (state == null || state.lastRetrieve == null || state.lastEval == null) {
            return false;
        }
        if (state.evaluatedSeq != state.retrieveSeq) {
            return false;
        }
        if (state.currentQuery != null && state.lastRetrieve.getQuery() != null
                && !state.currentQuery.equals(state.lastRetrieve.getQuery())) {
            return false;
        }
        if (state.lastEval.isPassed() || state.rewriteHalted) {
            return true;
        }
        return state.rewriteCount >= Math.max(ragProperties.getRewriteMax(), 0);
    }

    private void completeMissingLoop(String question, ChatAnswerVO answer, SseEmitter emitter) {
        RagToolContext.State state = RagToolContext.require();
        int maxRewrite = Math.max(ragProperties.getRewriteMax(), 0);
        if (state.lastRetrieve == null) {
            addStep(answer, emitter, "agent", "工具编排补齐",
                    state.toolInvoked ? "模型未完成检索，后端补齐检索评估" : "模型未调用工具，后端按固定流程补齐");
            runDeterministicLoop(question, answer, emitter);
            return;
        }
        if (state.currentQuery != null && state.lastRetrieve.getQuery() != null
                && !state.currentQuery.equals(state.lastRetrieve.getQuery())) {
            retrieveAndRecord(state.currentQuery, answer, emitter);
        }
        ensureEvaluated(question, answer, emitter);
        while (state.lastEval != null && !state.lastEval.isPassed() && state.rewriteCount < maxRewrite) {
            addStep(answer, emitter, "agent", "工具编排补齐", "评估未通过且改写未满 " + maxRewrite + " 轮，继续改写重试");
            if (!rewriteAndRecord(question, answer, emitter)) {
                break;
            }
            retrieveAndRecord(state.currentQuery, answer, emitter);
            evaluateAndRecord(question, answer, emitter);
        }
        if (state.lastEval != null && !state.lastEval.isPassed()) {
            ensureEvaluated(question, answer, emitter);
        }
    }

    private void runDeterministicLoop(String question, ChatAnswerVO answer, SseEmitter emitter) {
        RagToolContext.State state = RagToolContext.require();
        int maxRewrite = Math.max(ragProperties.getRewriteMax(), 0);
        String fallbackQuery = state.evalQuestion == null || state.evalQuestion.isBlank() ? question : state.evalQuestion;
        String currentQuery = state.currentQuery == null || state.currentQuery.isBlank() ? fallbackQuery : state.currentQuery;
        retrieveAndRecord(currentQuery, answer, emitter);
        evaluateAndRecord(question, answer, emitter);
        while (state.lastEval != null && !state.lastEval.isPassed() && state.rewriteCount < maxRewrite) {
            if (!rewriteAndRecord(question, answer, emitter)) {
                break;
            }
            retrieveAndRecord(state.currentQuery, answer, emitter);
            evaluateAndRecord(question, answer, emitter);
        }
    }

    private void retrieveAndRecord(String query, ChatAnswerVO answer, SseEmitter emitter) {
        var retrieveResult = ragTools.retrieveHits(query);
        addStep(answer, emitter, "retrieve", "检索增强",
                "查询「%s」，稠密 %d 条，稀疏 %d 条，RRF %d 条，精排%s，返回 %d 条"
                        .formatted(query,
                                retrieveResult.getDenseHits().size(),
                                retrieveResult.getSparseHits().size(),
                                retrieveResult.getRrfHits().size(),
                                retrieveResult.isRerankUsed() ? "已启用" : "回退 RRF",
                                retrieveResult.getHits().size()));
    }

    private void evaluateAndRecord(String question, ChatAnswerVO answer, SseEmitter emitter) {
        RagToolContext.State state = RagToolContext.require();
        String asked = state.evalQuestion == null || state.evalQuestion.isBlank() ? question : state.evalQuestion;
        EvalResult evalResult = ragTools.evaluateHits(asked, state.hits);
        addStep(answer, emitter, "evaluate", "置信度评估", ragJudgeService.formatEval(evalResult));
    }

    private void ensureEvaluated(String question, ChatAnswerVO answer, SseEmitter emitter) {
        RagToolContext.State state = RagToolContext.require();
        if (state.lastEval == null || state.evaluatedSeq != state.retrieveSeq) {
            evaluateAndRecord(question, answer, emitter);
        }
    }

    private boolean rewriteAndRecord(String question, ChatAnswerVO answer, SseEmitter emitter) {
        RagToolContext.State state = RagToolContext.require();
        RewriteResult rewrite = ragTools.rewriteInternal(
                question,
                ragTools.formatHits(state.hits),
                state.lastEval == null ? "" : ragJudgeService.formatEval(state.lastEval)
        );
        String rewritten = rewrite.getQuery() == null ? state.currentQuery : rewrite.getQuery().trim();
        String current = state.currentQuery == null ? "" : state.currentQuery;
        if (rewritten == null || rewritten.isEmpty() || rewritten.equals(current)) {
            state.rewriteHalted = true;
            addStep(answer, emitter, "rewrite", "查询改写跳过",
                    rewrite.getReason() == null ? "改写结果与当前查询相同" : rewrite.getReason());
            return false;
        }
        state.rewriteCount++;
        state.currentQuery = rewritten;
        addStep(answer, emitter, "rewrite", "查询改写 " + state.rewriteCount,
                rewritten + "；" + (rewrite.getReason() == null ? "" : rewrite.getReason()));
        return true;
    }

    private String generate(String question, String history, List<RetrieveHitVO> hits, SseEmitter emitter) {
        if (emitter != null && ragLlmClient.available()) {
            try {
                String streamed = ragLlmClient.stream(
                        "generate",
                        ragJudgeService.generateSystemPrompt(),
                        ragJudgeService.generateUserPrompt(question, history, ragJudgeService.buildContext(hits)),
                        token -> {
                            if (token == null || token.isEmpty()) {
                                return;
                            }
                            try {
                                emitter.send(SseEmitter.event().name("token").data(token));
                            } catch (IOException e) {
                                throw new BusinessException(ErrorCode.OPERATION_ERROR, "流式输出中断");
                            }
                        }
                );
                if (streamed != null && !streamed.isBlank()) {
                    return streamed.trim();
                }
            } catch (BusinessException e) {
                throw e;
            } catch (Exception ignored) {
                // 模型流式失败时回退整段生成
            }
        }
        String generated = ragJudgeService.generate(question, history, hits);
        emitAnswer(emitter, generated);
        return generated;
    }

    private void addStep(ChatAnswerVO answer, SseEmitter emitter, String type, String title, String detail) {
        ChatStepVO step = new ChatStepVO();
        step.setType(type);
        step.setTitle(title);
        step.setDetail(detail);
        emitExistingStep(answer, emitter, step);
    }

    private void emitExistingStep(ChatAnswerVO answer, SseEmitter emitter, ChatStepVO step) {
        answer.getSteps().add(step);
        if (emitter == null) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().name("step").data(step));
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "流式输出中断");
        }
    }

    private void emitAnswer(SseEmitter emitter, String text) {
        if (emitter == null || text == null) {
            return;
        }
        try {
            emitter.send(SseEmitter.event().name("token").data(text));
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "流式输出中断");
        }
    }

    private void attachTrace(ChatAnswerVO answer, User loginUser) {
        String traceId = ragTraceService.currentTraceId();
        answer.setTraceId(traceId);
        if (isAdmin(loginUser)) {
            answer.setTraceUrl(ragTraceService.traceUrl(traceId));
        }
    }

    private void hideTraceIfNeeded(ChatAnswerVO answer, User loginUser) {
        if (answer == null || isAdmin(loginUser)) {
            return;
        }
        answer.setTraceId(null);
        answer.setTraceUrl(null);
    }

    private boolean isAdmin(User user) {
        if (user == null || user.getUserRole() == null) {
            return false;
        }
        String role = user.getUserRole();
        return "admin".equals(role) || "1".equals(role);
    }

    private String round(double value) {
        return String.format("%.4f", value);
    }

    private String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        String compact = text.replace('\n', ' ').trim();
        return compact.length() <= 80 ? compact : compact.substring(0, 80) + "…";
    }
}
