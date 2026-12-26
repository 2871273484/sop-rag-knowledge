package com.soprag.rag;

import com.soprag.service.FaqService;
import jakarta.annotation.Resource;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * FAQ 前置检索工具。命中后由问答入口直接返回标准答案，不再进入大模型编排。
 */
@Component
public class FaqTools {

    @Resource
    private FaqService faqService;

    @Tool(description = "FAQ 前置检索。对用户问题做向量相似度匹配，达到 0.95 时返回标准答案，否则返回未命中。")
    public String matchFaq(@ToolParam(description = "用户原始问题") String question) {
        FaqHit hit = faqService.findBest(question);
        if (hit == null) {
            return "FAQ_MISS";
        }
        return "FAQ_HIT\ncode=" + hit.getCode()
                + "\nscore=" + hit.getScore()
                + "\nanswer=" + hit.getAnswer();
    }

    public FaqHit match(String question) {
        return faqService.findBest(question);
    }

    public FaqHit match(String question, java.util.Set<String> allowedDocumentCodes) {
        return faqService.findBest(question, allowedDocumentCodes);
    }
}
