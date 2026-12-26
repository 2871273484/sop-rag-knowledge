package com.soprag.rag;

import com.soprag.config.RagProperties;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import com.soprag.model.vo.retrieve.RetrieveResultVO;
import com.soprag.service.HybridRetrieveService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class RagTools {

    @Resource
    private HybridRetrieveService hybridRetrieveService;

    @Resource
    private RagJudgeService ragJudgeService;

    @Resource
    private RagProperties ragProperties;

    @Resource
    private RagTraceService ragTraceService;

    @Tool(description = "检索 SOP 知识库，返回双向量混合检索、RRF 融合和 Reranker 精排后的 Top5 片段及分数")
    public String retrieveSop(
            @ToolParam(description = "检索查询，首轮用用户原问题，改写后用新查询") String query,
            ToolContext toolContext
    ) {
        RagToolContext.bind(toolContext);
        RagToolContext.State state = RagToolContext.require();
        state.toolInvoked = true;
        int maxRound = Math.max(ragProperties.getRewriteMax(), 0) + 1;
        if (state.retrieveRound >= maxRound && state.lastRetrieve != null) {
            log.info("检索工具达到轮次上限 {}", maxRound);
            return "检索轮次已达上限。请基于当前召回评估，或在改写次数用尽后结束。\n"
                    + ragJudgeService.formatHits(state.hits);
        }
        String actualQuery = firstNonBlank(query, state.currentQuery, state.question);
        RetrieveResultVO result = retrieveHits(actualQuery);
        log.info("工具调用 retrieveSop: {}", actualQuery);
        RagToolContext.step("retrieve", "检索增强工具",
                "查询「%s」，稠密 %d 条，稀疏 %d 条，RRF %d 条，精排%s，返回 %d 条"
                        .formatted(actualQuery,
                                size(result.getDenseHits()),
                                size(result.getSparseHits()),
                                size(result.getRrfHits()),
                                result.isRerankUsed() ? "已启用" : "回退 RRF",
                                size(result.getHits())));
        return "当前查询：「" + actualQuery + "」\n" + ragJudgeService.formatHits(result.getHits());
    }

    @Tool(description = "评估当前 Top5 片段能否回答用户原问题。至少 3 条相关才通过，并给出每条相关或不相关的理由")
    public String evaluateContext(
            @ToolParam(description = "用户原始问题") String question,
            @ToolParam(description = "检索到的片段文本，可空，空则使用本轮召回结果", required = false) String snippets,
            ToolContext toolContext
    ) {
        RagToolContext.bind(toolContext);
        RagToolContext.State state = RagToolContext.require();
        state.toolInvoked = true;
        if (state.lastRetrieve == null) {
            return "还没有检索结果，请先调用 retrieveSop。";
        }
        String asked = firstNonBlank(state.evalQuestion, state.question, question);
        EvalResult result = evaluateHits(asked, currentHits());
        log.info("工具调用 evaluateContext: passed={}, relevant={}", result.isPassed(), result.getRelevantCount());
        RagToolContext.step("evaluate", "置信度评估工具", ragJudgeService.formatEval(result));
        String verdict = ragJudgeService.formatEval(result);
        if (result.isPassed()) {
            return verdict + "\n评估已通过，停止继续检索，回复 EVAL_PASSED。";
        }
        if (state.rewriteCount >= Math.max(ragProperties.getRewriteMax(), 0)) {
            return verdict + "\n改写次数已用尽，停止调用工具，回复 EVAL_FAILED。";
        }
        return verdict + "\n评估未通过，可调用 rewriteQuery 后重新检索。剩余改写 "
                + (Math.max(ragProperties.getRewriteMax(), 0) - state.rewriteCount) + " 轮。";
    }

    @Tool(description = "评估未通过时，把口语化提问改写成更贴近 SOP 书面语的检索查询。最多改写 2 轮")
    public String rewriteQuery(
            @ToolParam(description = "用户原始问题") String question,
            @ToolParam(description = "上一轮召回片段，可空", required = false) String snippets,
            @ToolParam(description = "评估未通过的原因，可空", required = false) String reason,
            ToolContext toolContext
    ) {
        RagToolContext.bind(toolContext);
        RagToolContext.State state = RagToolContext.require();
        state.toolInvoked = true;
        int maxRewrite = Math.max(ragProperties.getRewriteMax(), 0);
        if (state.lastEval == null) {
            return "尚未评估当前召回，请先调用 evaluateContext。";
        }
        if (state.lastEval.isPassed()) {
            return "评估已通过，不要改写，回复 EVAL_PASSED。";
        }
        if (state.rewriteCount >= maxRewrite) {
            log.info("改写工具达到上限 {}", maxRewrite);
            return "改写已达上限 " + maxRewrite + " 轮，停止改写，回复 EVAL_FAILED。";
        }
        RewriteResult rewrite = rewriteInternal(
                firstNonBlank(state.question, question),
                snippets,
                firstNonBlank(reason, ragJudgeService.formatEval(state.lastEval))
        );
        String rewritten = rewrite.getQuery() == null ? "" : rewrite.getQuery().trim();
        String current = state.currentQuery == null ? "" : state.currentQuery;
        if (rewritten.isEmpty() || rewritten.equals(current)) {
            state.rewriteHalted = true;
            RagToolContext.step("rewrite", "查询改写工具",
                    rewrite.getReason() == null ? "改写结果与当前查询相同，停止重试" : rewrite.getReason());
            return "改写结果与当前查询相同，停止重试。当前查询：「" + current + "」。若评估仍未通过，回复 EVAL_FAILED。";
        }
        state.rewriteCount++;
        state.currentQuery = rewritten;
        log.info("工具调用 rewriteQuery: {} -> {}", current, rewritten);
        RagToolContext.step("rewrite", "查询改写工具 " + state.rewriteCount,
                rewritten + "；" + (rewrite.getReason() == null ? "" : rewrite.getReason()));
        return "改写后的查询：「" + rewritten + "」。请用这个查询再次调用 retrieveSop，然后 evaluateContext。"
                + "\n改写理由：" + (rewrite.getReason() == null ? "" : rewrite.getReason())
                + "\n已用改写 " + state.rewriteCount + " / " + maxRewrite + " 轮。";
    }

    public RetrieveResultVO retrieveHits(String query) {
        RagToolContext.State state = RagToolContext.require();
        RetrieveResultVO result = ragTraceService.observe("retrieve", "retriever",
                query,
                () -> hybridRetrieveService.retrieve(query, state.allowedDocumentIds));
        state.currentQuery = query;
        state.lastRetrieve = result;
        state.hits = result.getHits() == null ? List.of() : result.getHits();
        state.retrieveRound++;
        state.retrieveSeq++;
        state.lastEval = null;
        return result;
    }

    public EvalResult evaluateHits(String question, List<RetrieveHitVO> hits) {
        EvalResult result = ragTraceService.observe("evaluate", "evaluator",
                question,
                () -> ragJudgeService.evaluate(question, hits));
        RagToolContext.State state = RagToolContext.require();
        state.lastEval = result;
        state.evaluatedSeq = state.retrieveSeq;
        if (hits != null) {
            state.hits = hits;
        }
        return result;
    }

    public RewriteResult rewriteInternal(String question, String snippets, String reason) {
        String asked = question;
        String recalled = snippets;
        String failReason = reason;
        RagToolContext.State state = RagToolContext.current();
        if (state != null) {
            if (asked == null || asked.isBlank()) {
                asked = state.question;
            }
            if ((recalled == null || recalled.isBlank()) && state.hits != null) {
                recalled = ragJudgeService.formatHits(state.hits);
            }
            if ((failReason == null || failReason.isBlank()) && state.lastEval != null) {
                failReason = ragJudgeService.formatEval(state.lastEval);
            }
        }
        String history = state == null ? "" : state.history;
        String rewriteQuestion = asked;
        String rewriteSnippets = recalled;
        String rewriteReason = failReason;
        String rewriteHistory = history;
        return ragTraceService.observe("rewrite", "span",
                rewriteQuestion,
                () -> ragJudgeService.rewrite(rewriteQuestion, rewriteSnippets, rewriteReason, rewriteHistory));
    }

    public String formatHits(List<RetrieveHitVO> hits) {
        return ragJudgeService.formatHits(hits);
    }

    private List<RetrieveHitVO> currentHits() {
        RagToolContext.State state = RagToolContext.current();
        if (state == null || state.hits == null) {
            return List.of();
        }
        return state.hits;
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    private int size(List<?> list) {
        return list == null ? 0 : list.size();
    }
}
