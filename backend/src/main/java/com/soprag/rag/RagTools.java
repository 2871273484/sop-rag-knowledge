package com.soprag.rag;

import com.soprag.model.vo.retrieve.RetrieveHitVO;
import com.soprag.model.vo.retrieve.RetrieveResultVO;
import com.soprag.service.HybridRetrieveService;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class RagTools {

    @Resource
    private HybridRetrieveService hybridRetrieveService;

    @Resource
    private RagJudgeService ragJudgeService;

    @Tool(description = "检索 SOP 知识库，返回双向量混合检索、RRF 融合和 Reranker 精排后的 Top5 片段")
    public String retrieveSop(@ToolParam(description = "检索查询") String query) {
        RetrieveResultVO result = hybridRetrieveService.retrieve(query);
        if (result.getHits().isEmpty()) {
            return "未检索到相关 SOP 片段";
        }
        return formatHits(result.getHits());
    }

    @Tool(description = "评估 Top5 片段能否回答用户问题，至少 3 条相关才通过")
    public String evaluateContext(
            @ToolParam(description = "用户原始问题") String question,
            @ToolParam(description = "检索到的片段文本") String snippets
    ) {
        return ragJudgeService.evaluateFromText(question, snippets);
    }

    @Tool(description = "把口语化提问改写成更贴近 SOP 书面语的检索查询")
    public String rewriteQuery(
            @ToolParam(description = "用户原始问题") String question,
            @ToolParam(description = "上一轮召回片段") String snippets,
            @ToolParam(description = "评估未通过的原因") String reason
    ) {
        RewriteResult rewrite = ragJudgeService.rewrite(question, snippets, reason);
        return rewrite.getQuery();
    }

    public String formatHits(List<RetrieveHitVO> hits) {
        return hits.stream()
                .map(hit -> "[" + hit.getChunkId() + "] "
                        + nullToEmpty(hit.getDocumentCode()) + " "
                        + nullToEmpty(hit.getDocumentTitle()) + " "
                        + nullToEmpty(hit.getSectionNo()) + "\n"
                        + nullToEmpty(hit.getContent()))
                .collect(Collectors.joining("\n\n"));
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
