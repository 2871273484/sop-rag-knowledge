package com.soprag.chunk;

import com.soprag.config.EmbedProperties;
import com.soprag.model.vo.parse.ParsedBlockVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParentChildChunkerTest {

    private final ParentChildChunker chunker = new ParentChildChunker();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(chunker, "embedProperties", new EmbedProperties());
    }

    @Test
    void shouldBuildParentAndChildChunksFromSopBlocks() {
        List<ParsedBlockVO> blocks = new ArrayList<>();
        blocks.add(block("PARAGRAPH", null, "封面", "回流焊作业指导书"));
        blocks.add(block("HEADING", 1, "1", "1 目的"));
        blocks.add(block("PARAGRAPH", null, "1", "本文件规定回流焊炉日常作业要求。"));
        blocks.add(block("HEADING", 2, "4.1", "4.1 物料与工装"));
        blocks.add(block("CLAUSE", 3, "4.1.1", "4.1.1 锡膏回温不少于 4 小时。"));
        blocks.add(block("TABLE_ROW", null, "4.1", "回流温度 | 245℃"));

        List<ChunkDraft> drafts = chunker.chunk(blocks);
        long parents = drafts.stream().filter(ChunkDraft::isParent).count();
        long children = drafts.stream().filter(item -> !item.isParent()).count();

        assertEquals(3, parents);
        assertTrue(children >= 3);
        assertTrue(drafts.stream().anyMatch(item -> !item.isParent() && item.getContent().contains("锡膏回温")));
        assertTrue(drafts.stream().filter(item -> !item.isParent()).allMatch(item -> item.getParentIndex() >= 0));
        assertFalse(drafts.stream().anyMatch(item -> item.isParent() && item.getContent().isBlank()));
    }

    @Test
    void longChildShouldSplitWithOverlap() {
        String sentence = "操作人员确认轨道宽度后启动传送带。";
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            builder.append(sentence);
        }
        List<String> parts = chunker.splitByLimit(builder.toString(), 80, 20);
        assertTrue(parts.size() > 1);
        assertTrue(parts.get(0).length() > 20);
    }

    private ParsedBlockVO block(String type, Integer level, String sectionNo, String text) {
        ParsedBlockVO block = new ParsedBlockVO();
        block.setType(type);
        block.setLevel(level);
        block.setSectionNo(sectionNo);
        block.setPageNo(1);
        block.setText(text);
        return block;
    }
}
