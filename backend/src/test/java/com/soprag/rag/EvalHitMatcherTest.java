package com.soprag.rag;

import com.soprag.model.vo.retrieve.RetrieveHitVO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvalHitMatcherTest {

    @Test
    void hitsWhenTop5ContainsGoldFragment() {
        RetrieveHitVO miss = hit("SOP-DA-004", "银胶回温 60 分钟");
        RetrieveHitVO gold = hit("SOP-WB-003", "WB-08 机台焊接温度标准值为 260±5℃");
        assertTrue(EvalHitMatcher.hit("SOP-WB-003", List.of("260±5"), List.of(miss, gold), 5));
    }

    @Test
    void missesWhenFragmentNotInTop5() {
        RetrieveHitVO other = hit("SOP-WB-003", "清洁加热台和轨道");
        assertFalse(EvalHitMatcher.hit("SOP-WB-003", List.of("260±5"), List.of(other), 5));
    }

    @Test
    void missesWhenOnlySixthHitMatches() {
        RetrieveHitVO gold = hit("SOP-WB-003", "焊接温度标准值为 260±5℃");
        List<RetrieveHitVO> hits = List.of(
                hit("SOP-DA-004", "a"),
                hit("SOP-DA-004", "b"),
                hit("SOP-DA-004", "c"),
                hit("SOP-DA-004", "d"),
                hit("SOP-DA-004", "e"),
                gold
        );
        assertFalse(EvalHitMatcher.hit("SOP-WB-003", List.of("260±5"), hits, 5));
    }

    private RetrieveHitVO hit(String documentCode, String content) {
        RetrieveHitVO vo = new RetrieveHitVO();
        vo.setDocumentCode(documentCode);
        vo.setContent(content);
        return vo;
    }
}
