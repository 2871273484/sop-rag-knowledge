package com.soprag.rag;

import com.soprag.model.vo.chat.ChatCitationVO;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CitationSupportTest {

    @Test
    void bindKeepsOnlyWhitelistedIndexes() {
        List<RetrieveHitVO> hits = List.of(hit("SOP-WB-003", "5.2.1", "WB-08 机台焊接温度标准值为 260±5℃"));
        List<ChatCitationVO> citations = CitationSupport.bind(hits, "焊接温度按原文执行 260±5℃ [1]");
        assertEquals(1, citations.size());
        assertTrue(citations.getFirst().isCited());
        assertTrue(citations.getFirst().isVerified());
        assertTrue(citations.getFirst().isNumberMatched());
        assertEquals(List.of(9), CitationSupport.invalidIndexes("见 [9]", 1));
    }

    @Test
    void numberMismatchMarksRisk() {
        List<RetrieveHitVO> hits = List.of(hit("SOP-WB-003", "5.2.1", "WB-08 机台焊接温度标准值为 260±5℃"));
        List<ChatCitationVO> citations = CitationSupport.bind(hits, "焊接温度大约 280℃ [1]");
        assertFalse(citations.getFirst().isNumberMatched());
    }

    private RetrieveHitVO hit(String code, String section, String content) {
        RetrieveHitVO hit = new RetrieveHitVO();
        hit.setChunkId(1L);
        hit.setDocumentId(2L);
        hit.setDocumentCode(code);
        hit.setSectionNo(section);
        hit.setContent(content);
        hit.setParentContent(content);
        return hit;
    }
}
