package com.soprag.rag;

import com.soprag.config.RagProperties;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import jakarta.annotation.Resource;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class RagJudgeService {

    @Autowired(required = false)
    private ChatClient ragChatClient;

    @Resource
    private RagProperties ragProperties;

    public boolean llmAvailable() {
        return ragChatClient != null;
    }

    public EvalResult evaluate(String question, List<RetrieveHitVO> hits) {
        if (hits == null || hits.isEmpty()) {
            EvalResult empty = new EvalResult();
            empty.setPassed(false);
            empty.setRelevantCount(0);
            empty.setSummary("没有召回可用片段");
            return empty;
        }
        if (ragChatClient != null) {
            try {
                return evaluateByLlm(question, hits);
            } catch (Exception ignored) {
                // 模型不可用时退回精排分数
            }
        }
        return evaluateByScore(hits);
    }

    public String evaluateFromText(String question, String snippets) {
        EvalResult result = evaluate(question, List.of());
        if (snippets != null && !snippets.isBlank() && ragChatClient != null) {
            try {
                String content = ragChatClient.prompt()
                        .system("你判断 SOP 片段是否能回答问题。只输出 JSON。")
                        .user("问题：%s\n片段：%s\n输出 {\"passed\":true,\"relevantCount\":3,\"summary\":\"...\"}".formatted(question, snippets))
                        .call()
                        .content();
                return content == null ? result.getSummary() : content;
            } catch (Exception ignored) {
                return result.getSummary();
            }
        }
        return result.getSummary();
    }

    public RewriteResult rewrite(String question, String snippets, String reason) {
        RewriteResult fallback = new RewriteResult();
        fallback.setQuery(question);
        fallback.setReason("模型未启动，沿用原问题");
        if (ragChatClient == null) {
            return fallback;
        }
        try {
            BeanOutputConverter<RewriteResult> converter = new BeanOutputConverter<>(RewriteResult.class);
            String content = ragChatClient.prompt()
                    .system("""
                            你负责把车间工程师的口语提问改写成适合检索 SOP 文档的查询，只做改写，不回答问题。
                            俗称换成 SOP 里的标准术语。原问题里的机台型号和 SOP 编号原样保留，不许改。
                            不允许加上用户没问的条件。
                            """)
                    .user("""
                            用户原问题：%s
                            上一轮召回片段：
                            %s
                            评估未通过原因：%s
                            %s
                            """.formatted(question, snippets == null ? "" : snippets, reason == null ? "" : reason, converter.getFormat()))
                    .call()
                    .content();
            RewriteResult parsed = converter.convert(content);
            if (parsed == null || parsed.getQuery() == null || parsed.getQuery().isBlank()) {
                return fallback;
            }
            parsed.setQuery(parsed.getQuery().trim());
            return parsed;
        } catch (Exception e) {
            return fallback;
        }
    }

    public String generate(String question, String history, List<RetrieveHitVO> hits) {
        String context = buildContext(hits);
        if (ragChatClient != null) {
            try {
                String content = ragChatClient.prompt()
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
                                """.formatted(history == null ? "" : history, question, context))
                        .call()
                        .content();
                if (content != null && !content.isBlank()) {
                    return content.trim();
                }
            } catch (Exception ignored) {
                // 回退到原文摘录
            }
        }
        return excerptAnswer(hits);
    }

    public String excerptAnswer(List<RetrieveHitVO> hits) {
        if (hits == null || hits.isEmpty()) {
            return "当前知识库没有找到对应标准。请联系值班工程师或工艺工程师确认。";
        }
        StringBuilder builder = new StringBuilder("模型服务未返回结果，下面是检索到的 SOP 原文：\n");
        int index = 1;
        for (RetrieveHitVO hit : hits) {
            builder.append(index++).append(". [")
                    .append(hit.getDocumentCode() == null ? "" : hit.getDocumentCode())
                    .append(" ")
                    .append(hit.getSectionNo() == null ? "" : hit.getSectionNo())
                    .append("] ")
                    .append(hit.getContent())
                    .append('\n');
        }
        return builder.toString().trim();
    }

    public String refuseAnswer(List<RetrieveHitVO> hits) {
        StringBuilder builder = new StringBuilder("当前检索结果置信度不足，不能作为作业依据。请联系值班工程师或工艺工程师确认。");
        if (hits != null && !hits.isEmpty()) {
            builder.append("\n已获取摘要：\n");
            int index = 1;
            for (RetrieveHitVO hit : hits) {
                builder.append(index++).append(". ")
                        .append(hit.getDocumentCode() == null ? "" : hit.getDocumentCode())
                        .append(" ")
                        .append(hit.getContent() == null ? "" : hit.getContent())
                        .append('\n');
            }
        }
        return builder.toString().trim();
    }

    public String buildContext(List<RetrieveHitVO> hits) {
        StringBuilder builder = new StringBuilder();
        int index = 1;
        for (RetrieveHitVO hit : hits) {
            builder.append("片段").append(index++).append(" [")
                    .append(hit.getDocumentCode() == null ? "" : hit.getDocumentCode())
                    .append(" ")
                    .append(hit.getSectionNo() == null ? "" : hit.getSectionNo())
                    .append("]\n子块：")
                    .append(hit.getContent() == null ? "" : hit.getContent())
                    .append("\n父块：")
                    .append(hit.getParentContent() == null ? hit.getContent() : hit.getParentContent())
                    .append("\n\n");
        }
        return builder.toString();
    }

    private EvalResult evaluateByLlm(String question, List<RetrieveHitVO> hits) {
        BeanOutputConverter<LlmEvalPayload> converter = new BeanOutputConverter<>(LlmEvalPayload.class);
        String content = ragChatClient.prompt()
                .system("""
                        你评估检索片段是否真正能回答用户问题。
                        能直接帮助回答或提供必要上下文才算相关。只是主题相近但不能回答具体问题，判不相关。
                        例如用户问焊接温度设多少，只讲焊接前准备的片段不相关。
                        """)
                .user("""
                        用户问题：%s
                        片段：
                        %s
                        %s
                        """.formatted(question, buildContext(hits), converter.getFormat()))
                .call()
                .content();
        LlmEvalPayload payload = converter.convert(content);
        EvalResult result = new EvalResult();
        List<EvalItem> items = new ArrayList<>();
        int relevant = 0;
        if (payload != null && payload.items != null) {
            for (LlmEvalItem item : payload.items) {
                EvalItem evalItem = new EvalItem();
                evalItem.setIndex(item.index);
                evalItem.setRelevant(item.relevant);
                evalItem.setReason(item.reason);
                items.add(evalItem);
                if (item.relevant) {
                    relevant++;
                }
            }
        }
        result.setItems(items);
        result.setRelevantCount(relevant);
        result.setPassed(relevant >= ragProperties.getEvalMinRelevant());
        result.setSummary(payload == null || payload.summary == null
                ? "相关片段 %d 条".formatted(relevant)
                : payload.summary);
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
        Double topScore = hits.getFirst().getRerankScore();
        boolean topHitStrong = topScore != null && topScore >= 0.30;
        result.setPassed(relevant >= ragProperties.getEvalMinRelevant()
                || topHitStrong
                || (hits.size() < ragProperties.getEvalMinRelevant() && relevant == hits.size() && relevant > 0));
        result.setSummary("按检索分数判定，相关 %d / %d".formatted(relevant, hits.size()));
        return result;
    }

    public static class LlmEvalPayload {
        public List<LlmEvalItem> items;
        public String summary;
    }

    public static class LlmEvalItem {
        public int index;
        public boolean relevant;
        public String reason;
    }
}
