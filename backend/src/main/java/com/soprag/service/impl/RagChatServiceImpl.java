package com.soprag.service.impl;

import com.soprag.common.ErrorCode;
import com.soprag.config.RagProperties;
import com.soprag.exception.BusinessException;
import com.soprag.model.vo.chat.ChatAnswerVO;
import com.soprag.model.vo.chat.ChatStepVO;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import com.soprag.model.vo.retrieve.RetrieveResultVO;
import com.soprag.rag.ChatMemoryService;
import com.soprag.rag.EvalResult;
import com.soprag.rag.FaqHit;
import com.soprag.rag.RagJudgeService;
import com.soprag.rag.RagTools;
import com.soprag.rag.RewriteResult;
import com.soprag.service.FaqService;
import com.soprag.service.HybridRetrieveService;
import com.soprag.service.RagChatService;
import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class RagChatServiceImpl implements RagChatService {

    private final ExecutorService streamExecutor = Executors.newCachedThreadPool();

    @Resource
    private FaqService faqService;

    @Resource
    private HybridRetrieveService hybridRetrieveService;

    @Resource
    private RagJudgeService ragJudgeService;

    @Resource
    private ChatMemoryService chatMemoryService;

    @Resource
    private RagProperties ragProperties;

    @Resource
    private RagTools ragTools;

    @Autowired(required = false)
    private ChatClient ragChatClient;

    @Override
    public ChatAnswerVO ask(String question, String sessionId) {
        return run(question, sessionId, null);
    }

    @Override
    public SseEmitter stream(String question, String sessionId) {
        SseEmitter emitter = new SseEmitter(180_000L);
        streamExecutor.execute(() -> {
            try {
                ChatAnswerVO answer = run(question, sessionId, emitter);
                emitter.send(SseEmitter.event().name("done").data(answer));
                emitter.complete();
            } catch (Exception e) {
                try {
                    emitter.send(SseEmitter.event().name("error").data(e.getMessage() == null ? "问答失败" : e.getMessage()));
                } catch (IOException ignored) {
                    // 前端已断开
                }
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }

    private ChatAnswerVO run(String question, String sessionId, SseEmitter emitter) {
        String normalized = question == null ? "" : question.trim();
        if (normalized.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请输入问题");
        }
        String sid = chatMemoryService.ensureSessionId(sessionId);
        ChatAnswerVO answer = new ChatAnswerVO();
        answer.setSessionId(sid);
        answer.setQuestion(normalized);

        FaqHit faqHit = faqService.findBest(normalized);
        if (faqHit != null) {
            addStep(answer, emitter, "faq", "FAQ 前置命中", faqHit.getCode() + "，相似度 " + round(faqHit.getScore()));
            answer.setRoute("faq");
            answer.setFaqCode(faqHit.getCode());
            answer.setFaqScore(faqHit.getScore());
            answer.setAnswer(faqHit.getAnswer() + "\n来源：" + faqHit.getCode());
            chatMemoryService.append(sid, normalized, answer.getAnswer());
            emitAnswer(emitter, answer.getAnswer());
            return answer;
        }
        addStep(answer, emitter, "faq", "FAQ 未命中", "最高相似度低于 0.95，进入检索编排");

        String currentQuery = normalized;
        RetrieveResultVO retrieveResult = null;
        EvalResult evalResult = null;
        int rewriteCount = 0;
        int maxRewrite = Math.max(ragProperties.getRewriteMax(), 0);

        while (true) {
            retrieveResult = hybridRetrieveService.retrieve(currentQuery);
            addStep(answer, emitter, "retrieve", "检索增强",
                    "查询「%s」，稠密 %d 条，稀疏 %d 条，RRF %d 条，精排%s，返回 %d 条"
                            .formatted(currentQuery,
                                    retrieveResult.getDenseHits().size(),
                                    retrieveResult.getSparseHits().size(),
                                    retrieveResult.getRrfHits().size(),
                                    retrieveResult.isRerankUsed() ? "已启用" : "回退 RRF",
                                    retrieveResult.getHits().size()));

            evalResult = ragJudgeService.evaluate(normalized, retrieveResult.getHits());
            addStep(answer, emitter, "evaluate", "置信度评估",
                    evalResult.getSummary() + (evalResult.isPassed() ? "，通过" : "，未通过"));

            if (evalResult.isPassed()) {
                break;
            }
            if (rewriteCount >= maxRewrite) {
                break;
            }
            RewriteResult rewrite = ragJudgeService.rewrite(
                    normalized,
                    ragTools.formatHits(retrieveResult.getHits()),
                    evalResult.getSummary()
            );
            String rewritten = rewrite.getQuery() == null ? currentQuery : rewrite.getQuery().trim();
            if (rewritten.isEmpty() || rewritten.equals(currentQuery)) {
                addStep(answer, emitter, "rewrite", "查询改写跳过",
                        rewrite.getReason() == null ? "改写结果与当前查询相同" : rewrite.getReason());
                break;
            }
            rewriteCount++;
            currentQuery = rewritten;
            addStep(answer, emitter, "rewrite", "查询改写 " + rewriteCount,
                    currentQuery + "；" + (rewrite.getReason() == null ? "" : rewrite.getReason()));
        }

        answer.setRewriteCount(rewriteCount);
        List<RetrieveHitVO> hits = retrieveResult == null ? List.of() : retrieveResult.getHits();
        answer.setCitations(hits);

        if (evalResult != null && evalResult.isPassed() && !hits.isEmpty()) {
            answer.setRoute("rag");
            answer.setRefused(false);
            String generated = generate(normalized, chatMemoryService.historyText(sid), hits, emitter);
            answer.setAnswer(generated);
            addStep(answer, emitter, "generate", "答案生成", "已按检索片段组织回答");
        } else {
            answer.setRoute("refuse");
            answer.setRefused(true);
            answer.setAnswer(ragJudgeService.refuseAnswer(hits));
            addStep(answer, emitter, "refuse", "拒答", "重试后仍不足，返回已获取摘要");
            emitAnswer(emitter, answer.getAnswer());
        }
        chatMemoryService.append(sid, normalized, answer.getAnswer());
        return answer;
    }

    private String generate(String question, String history, List<RetrieveHitVO> hits, SseEmitter emitter) {
        if (emitter != null && ragChatClient != null) {
            try {
                StringBuilder builder = new StringBuilder();
                ragChatClient.prompt()
                        .system("""
                                你是封装厂 SOP 问答助手。只能依据给定片段回答。
                                关键参数和操作步骤必须原文摘录。片段里没有就回答“当前知识库没有找到对应标准”。
                                按步骤分条，每条后面标注片段编号。不要编造机台参数。
                                """)
                        .user("""
                                最近对话：
                                %s
                                用户问题：%s
                                检索片段：
                                %s
                                """.formatted(history == null ? "" : history, question, ragJudgeService.buildContext(hits)))
                        .stream()
                        .content()
                        .toStream()
                        .forEach(token -> {
                            if (token == null || token.isEmpty()) {
                                return;
                            }
                            builder.append(token);
                            try {
                                emitter.send(SseEmitter.event().name("token").data(token));
                            } catch (IOException e) {
                                throw new BusinessException(ErrorCode.OPERATION_ERROR, "流式输出中断");
                            }
                        });
                if (!builder.isEmpty()) {
                    return builder.toString().trim();
                }
            } catch (Exception ignored) {
                // 模型流式失败时回退整段生成
            }
        }
        String answer = ragJudgeService.generate(question, history, hits);
        emitAnswer(emitter, answer);
        return answer;
    }

    private void addStep(ChatAnswerVO answer, SseEmitter emitter, String type, String title, String detail) {
        ChatStepVO step = new ChatStepVO();
        step.setType(type);
        step.setTitle(title);
        step.setDetail(detail);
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

    private String round(double value) {
        return String.format("%.4f", value);
    }
}
