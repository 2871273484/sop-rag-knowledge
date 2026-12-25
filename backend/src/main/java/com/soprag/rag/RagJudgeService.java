package com.soprag.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.config.RagProperties;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class RagJudgeService {

    @Resource
    private RagLlmClient ragLlmClient;

    @Resource
    private RagProperties ragProperties;

    @Resource
    private ObjectMapper objectMapper;

    public boolean llmAvailable() {
        return ragLlmClient.available();
    }

    private ChatClient ragChatClient() {
        return ragLlmClient.client();
    }

    public EvalResult evaluate(String question, List<RetrieveHitVO> hits) {
        if (hits == null || hits.isEmpty()) {
            EvalResult empty = new EvalResult();
            empty.setPassed(false);
            empty.setRelevantCount(0);
            empty.setSummary("没有召回可用片段");
            return empty;
        }
        if (llmAvailable()) {
            try {
                EvalResult llmResult = evaluateByLlm(question, hits);
                if (llmResult.getItems() != null && !llmResult.getItems().isEmpty()) {
                    return llmResult;
                }
            } catch (Exception e) {
                log.warn("置信度评估模型失败，回退精排分数: {}", e.getMessage());
            }
        }
        return evaluateByScore(hits);
    }

    public String formatEval(EvalResult result) {
        if (result == null) {
            return "评估结果为空";
        }
        StringBuilder builder = new StringBuilder();
        builder.append(result.isPassed() ? "通过" : "未通过")
                .append("，相关 ")
                .append(result.getRelevantCount())
                .append(" 条。")
                .append(result.getSummary() == null ? "" : result.getSummary());
        if (result.getItems() != null) {
            for (EvalItem item : result.getItems()) {
                builder.append('\n')
                        .append(item.getIndex())
                        .append(". ")
                        .append(item.isRelevant() ? "相关" : "不相关")
                        .append("：")
                        .append(item.getReason() == null ? "" : item.getReason());
            }
        }
        if (!result.isPassed()) {
            builder.append("\n检索质量不够，需要结合不相关原因改写查询后重试。");
        }
        return builder.toString();
    }

    public String expandFollowUp(String question, String history) {
        if (question == null || question.isBlank()) {
            return "";
        }
        if (history == null || history.isBlank()) {
            return question.trim();
        }
        if (!llmAvailable()) {
            return question.trim();
        }
        try {
            String content = ragChatClient().prompt()
                    .system("""
                            你把依赖上文的追问补成一句完整的检索问题，只做补全，不回答工艺问题。
                            把“那个参数”“上一问”“哪个章节”这类指代换成上文里的具体对象、机台或参数。
                            当前问题已经完整时原样返回。
                            不要添加用户没问的条件，不要输出解释。
                            """)
                    .user("""
                            最近对话：
                            %s
                            当前问题：%s
                            只输出补全后的问题。
                            """.formatted(history, question.trim()))
                    .call()
                    .content();
            if (content != null && !content.isBlank()) {
                String expanded = content.trim();
                log.info("追问补全: {} -> {}", question, expanded);
                return expanded;
            }
        } catch (Exception e) {
            log.warn("追问补全失败: {}", e.getMessage());
        }
        return question.trim();
    }

    public RewriteResult rewrite(String question, String snippets, String reason) {
        return rewrite(question, snippets, reason, "");
    }

    public RewriteResult rewrite(String question, String snippets, String reason, String history) {
        RewriteResult fallback = new RewriteResult();
        fallback.setQuery(question);
        fallback.setReason("模型未启动，沿用原问题");
        if (!llmAvailable()) {
            return fallback;
        }
        try {
            BeanOutputConverter<RewriteResult> converter = new BeanOutputConverter<>(RewriteResult.class);
            String content = ragChatClient().prompt()
                    .system("""
                            你负责把车间工程师的口语提问改写成适合检索 SOP 文档的查询，只做改写，不回答问题。
                            俗称换成 SOP 里的标准术语，比如“那个胶水”换成“底部填充胶”。
                            原问题里的机台型号和 SOP 编号原样保留，不许改。
                            不允许加上用户没问的条件。
                            如果当前问题依赖上文，先结合最近对话把指代补全。
                            """)
                    .user("""
                            最近对话：
                            %s
                            用户原问题：%s
                            上一轮召回片段：
                            %s
                            评估未通过原因：%s
                            只输出改写后的查询和改写理由。
                            %s
                            """.formatted(
                            history == null ? "" : history,
                            question,
                            snippets == null ? "" : snippets,
                            reason == null ? "" : reason,
                            converter.getFormat()))
                    .call()
                    .content();
            RewriteResult parsed = parseRewrite(content, converter);
            if (parsed == null || parsed.getQuery() == null || parsed.getQuery().isBlank()) {
                return fallback;
            }
            parsed.setQuery(parsed.getQuery().trim());
            log.info("查询改写: {} -> {} ({})", question, parsed.getQuery(), parsed.getReason());
            return parsed;
        } catch (Exception e) {
            log.warn("查询改写失败: {}", e.getMessage());
            return fallback;
        }
    }

    public String generate(String question, String history, List<RetrieveHitVO> hits) {
        String context = buildContext(hits);
        if (llmAvailable()) {
            try {
                String content = ragChatClient().prompt()
                        .system(generateSystemPrompt())
                        .user(generateUserPrompt(question, history, context))
                        .call()
                        .content();
                if (content != null && !content.isBlank()) {
                    return content.trim();
                }
            } catch (Exception e) {
                log.warn("答案生成失败，回退原文摘录: {}", e.getMessage());
            }
        }
        return excerptAnswer(hits);
    }

    public String agentSystemPrompt() {
        return """
                你是封装厂 SOP 检索编排助手，只能通过工具获取知识库内容，不能凭记忆回答工艺问题。
                你可以使用三个工具：
                1. retrieveSop：按查询检索 SOP，返回 Top5 片段和分数。
                2. evaluateContext：评估当前 Top5 是否足以回答用户原问题。至少 3 条相关才通过。
                3. rewriteQuery：评估未通过时，把口语问题改写成更贴近 SOP 书面语的检索查询。
                工作顺序：
                - 如果最近对话能补全当前问题里的指代，先用补全后的查询调用 retrieveSop，再调用 evaluateContext。
                - 否则先用用户原问题调用 retrieveSop，再调用 evaluateContext。
                - 若评估通过，停止调用工具，只回复 EVAL_PASSED。
                - 若评估未通过，调用 rewriteQuery，再用返回的新查询调用 retrieveSop 和 evaluateContext。
                - 改写最多 2 轮。工具若提示已达上限或应拒答，停止调用工具，只回复 EVAL_FAILED。
                不要撰写最终作业答案，不要编造片段。评估必须针对补全后的检索问题。
                """;
    }

    public String generateSystemPrompt() {
        return """
                你是封装厂 SOP 问答助手。只能依据给定片段回答。
                关键参数和操作步骤必须原文摘录，不得改写成约数。
                片段里没有就回答“当前知识库没有找到对应标准”。
                按步骤分条，每条后面标注片段编号，例如 [1]。
                不要编造机台参数，不要引用未给出的片段编号。
                """;
    }

    public String generateUserPrompt(String question, String history, String context) {
        return """
                最近对话：
                %s
                用户问题：%s
                检索片段：
                %s
                """.formatted(history == null ? "" : history, question, context);
    }

    public String excerptAnswer(List<RetrieveHitVO> hits) {
        if (hits == null || hits.isEmpty()) {
            return "当前知识库没有找到对应标准。请联系值班工程师或工艺工程师确认。";
        }
        StringBuilder builder = new StringBuilder("下面按检索到的 SOP 原文摘录：\n");
        int index = 1;
        for (RetrieveHitVO hit : hits) {
            builder.append(index).append(". [")
                    .append(index)
                    .append("] ")
                    .append(hit.getDocumentCode() == null ? "" : hit.getDocumentCode())
                    .append(" ")
                    .append(hit.getSectionNo() == null ? "" : hit.getSectionNo())
                    .append(" ")
                    .append(hit.getContent() == null ? "" : hit.getContent())
                    .append('\n');
            index++;
        }
        return builder.toString().trim();
    }

    public String refuseAnswer(List<RetrieveHitVO> hits) {
        StringBuilder builder = new StringBuilder(
                "当前检索结果置信度不足，不能作为作业依据。请联系值班工程师或工艺工程师确认后再操作。"
        );
        if (hits != null && !hits.isEmpty()) {
            builder.append("\n已获取摘要：\n");
            int index = 1;
            for (RetrieveHitVO hit : hits) {
                builder.append(index++).append(". ")
                        .append(hit.getDocumentCode() == null ? "" : hit.getDocumentCode())
                        .append(" ")
                        .append(hit.getSectionNo() == null ? "" : hit.getSectionNo())
                        .append(" ")
                        .append(abbreviate(hit.getContent(), 80))
                        .append('\n');
            }
        } else {
            builder.append("\n本次没有召回到可用 SOP 片段。");
        }
        return builder.toString().trim();
    }

    public String buildContext(List<RetrieveHitVO> hits) {
        StringBuilder builder = new StringBuilder();
        int index = 1;
        for (RetrieveHitVO hit : hits) {
            builder.append("[").append(index++).append("] ")
                    .append(hit.getDocumentCode() == null ? "" : hit.getDocumentCode())
                    .append(" ")
                    .append(hit.getDocumentTitle() == null ? "" : hit.getDocumentTitle())
                    .append(" ")
                    .append(hit.getVersion() == null ? "" : hit.getVersion())
                    .append(" §")
                    .append(hit.getSectionNo() == null ? "" : hit.getSectionNo())
                    .append("\n子块：")
                    .append(hit.getContent() == null ? "" : hit.getContent())
                    .append("\n父块：")
                    .append(hit.getParentContent() == null ? hit.getContent() : hit.getParentContent())
                    .append("\n\n");
        }
        return builder.toString();
    }

    public String formatHits(List<RetrieveHitVO> hits) {
        if (hits == null || hits.isEmpty()) {
            return "未检索到相关 SOP 片段";
        }
        StringBuilder builder = new StringBuilder();
        int index = 1;
        for (RetrieveHitVO hit : hits) {
            builder.append("[").append(index++).append("] ")
                    .append(nullToEmpty(hit.getDocumentCode())).append(" ")
                    .append(nullToEmpty(hit.getDocumentTitle())).append(" ")
                    .append(nullToEmpty(hit.getSectionNo()))
                    .append(" 精排=").append(hit.getRerankScore() == null ? "-" : String.format("%.4f", hit.getRerankScore()))
                    .append('\n')
                    .append(nullToEmpty(hit.getContent()))
                    .append("\n\n");
        }
        return builder.toString().trim();
    }

    private EvalResult evaluateByLlm(String question, List<RetrieveHitVO> hits) {
        BeanOutputConverter<LlmEvalPayload> converter = new BeanOutputConverter<>(LlmEvalPayload.class);
        String content = ragChatClient().prompt()
                .system("""
                        你评估检索片段是否真正能回答用户问题。
                        能直接帮助回答或提供必要上下文才算相关。只是主题相近但不能回答具体问题，判不相关。
                        例如用户问焊接温度设多少，只讲焊接前准备的片段不相关。
                        必须对每一条片段给出 relevant 布尔值和 reason。
                        """)
                .user("""
                        用户问题：%s
                        片段：
                        %s
                        %s
                        """.formatted(question, buildContext(hits), converter.getFormat()))
                .call()
                .content();
        LlmEvalPayload payload = parseEval(content, converter);
        EvalResult result = new EvalResult();
        List<EvalItem> items = new ArrayList<>();
        int relevant = 0;
        for (int i = 0; i < hits.size(); i++) {
            LlmEvalItem matched = findItem(payload, i + 1);
            EvalItem evalItem = new EvalItem();
            evalItem.setIndex(i + 1);
            boolean ok = matched != null && matched.isRelevant();
            evalItem.setRelevant(ok);
            evalItem.setReason(matched == null || matched.getReason() == null
                    ? (ok ? "模型判定相关" : "模型未给出相关判定")
                    : matched.getReason());
            items.add(evalItem);
            if (ok) {
                relevant++;
            }
        }
        result.setItems(items);
        result.setRelevantCount(relevant);
        result.setPassed(relevant >= ragProperties.getEvalMinRelevant());
        result.setSummary(payload == null || payload.getSummary() == null
                ? "相关片段 %d / %d，门槛 %d".formatted(relevant, hits.size(), ragProperties.getEvalMinRelevant())
                : payload.getSummary());
        return result;
    }

    private EvalResult evaluateByScore(List<RetrieveHitVO> hits) {
        EvalResult result = new EvalResult();
        int relevant = 0;
        List<EvalItem> items = new ArrayList<>();
        for (int i = 0; i < hits.size(); i++) {
            RetrieveHitVO hit = hits.get(i);
            boolean ok;
            if (hit.getRerankScore() != null) {
                ok = hit.getRerankScore() >= ragProperties.getRerankRelatedScore();
            } else {
                ok = (hit.getDenseScore() != null && hit.getDenseScore() >= 0.5)
                        || (hit.getSparseScore() != null && hit.getSparseScore() > 0);
            }
            EvalItem item = new EvalItem();
            item.setIndex(i + 1);
            item.setRelevant(ok);
            item.setReason(ok ? "精排或稠密分数达到相关阈值" : "分数不足，视为不相关");
            items.add(item);
            if (ok) {
                relevant++;
            }
        }
        result.setItems(items);
        result.setRelevantCount(relevant);
        result.setPassed(relevant >= ragProperties.getEvalMinRelevant());
        result.setSummary("按检索分数判定，相关 %d / %d，门槛 %d"
                .formatted(relevant, hits.size(), ragProperties.getEvalMinRelevant()));
        return result;
    }

    private LlmEvalPayload parseEval(String content, BeanOutputConverter<LlmEvalPayload> converter) {
        if (content == null || content.isBlank()) {
            return null;
        }
        try {
            return converter.convert(content);
        } catch (Exception ignored) {
            try {
                return objectMapper.readValue(extractJson(content), LlmEvalPayload.class);
            } catch (Exception e) {
                log.warn("评估结果解析失败: {}", e.getMessage());
                return null;
            }
        }
    }

    private RewriteResult parseRewrite(String content, BeanOutputConverter<RewriteResult> converter) {
        if (content == null || content.isBlank()) {
            return null;
        }
        try {
            return converter.convert(content);
        } catch (Exception ignored) {
            try {
                return objectMapper.readValue(extractJson(content), RewriteResult.class);
            } catch (Exception e) {
                RewriteResult fallback = new RewriteResult();
                fallback.setQuery(content.trim());
                fallback.setReason("模型未按 JSON 返回，已把全文当作改写查询");
                return fallback;
            }
        }
    }

    private LlmEvalItem findItem(LlmEvalPayload payload, int index) {
        if (payload == null || payload.getItems() == null) {
            return null;
        }
        for (LlmEvalItem item : payload.getItems()) {
            if (item.getIndex() == index) {
                return item;
            }
        }
        if (index - 1 < payload.getItems().size()) {
            LlmEvalItem item = payload.getItems().get(index - 1);
            if (item.getIndex() <= 0) {
                return item;
            }
        }
        return null;
    }

    private String extractJson(String content) {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return content.substring(start, end + 1);
        }
        return content;
    }

    private String abbreviate(String text, int max) {
        if (text == null) {
            return "";
        }
        String compact = text.replace('\n', ' ').trim();
        if (compact.length() <= max) {
            return compact;
        }
        return compact.substring(0, max) + "…";
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    @Data
    public static class LlmEvalPayload {
        private List<LlmEvalItem> items;
        private String summary;
    }

    @Data
    public static class LlmEvalItem {
        private int index;
        private boolean relevant;
        private String reason;
    }
}
