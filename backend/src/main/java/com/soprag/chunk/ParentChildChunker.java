package com.soprag.chunk;

import com.soprag.config.EmbedProperties;
import com.soprag.model.vo.parse.ParsedBlockVO;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class ParentChildChunker {

    @Resource
    private EmbedProperties embedProperties;

    public List<ChunkDraft> chunk(List<ParsedBlockVO> blocks) {
        List<ChunkDraft> drafts = new ArrayList<>();
        if (blocks == null || blocks.isEmpty()) {
            return drafts;
        }
        List<Section> sections = splitSections(blocks);
        int chunkIndex = 0;
        for (Section section : sections) {
            if (section.lines.isEmpty()) {
                continue;
            }
            String parentText = String.join("\n", section.lines);
            List<String> parentParts = splitByLimit(parentText, embedProperties.getParentMaxTokens(), 0);
            boolean attachChildren = true;
            for (String parentPart : parentParts) {
                ChunkDraft parent = new ChunkDraft();
                parent.setParent(true);
                parent.setChunkIndex(chunkIndex++);
                parent.setContent(parentPart);
                parent.setSectionNo(section.sectionNo);
                parent.setPageNo(section.pageNo);
                int parentIndex = drafts.size();
                drafts.add(parent);

                if (!attachChildren) {
                    continue;
                }
                attachChildren = false;
                List<String> childSources = section.childLines.isEmpty() ? List.of(parentPart) : section.childLines;
                for (String childSource : childSources) {
                    List<String> childParts = splitByLimit(
                            childSource,
                            embedProperties.getChildMaxTokens(),
                            embedProperties.getChildOverlapTokens()
                    );
                    for (String childPart : childParts) {
                        ChunkDraft child = new ChunkDraft();
                        child.setParent(false);
                        child.setParentIndex(parentIndex);
                        child.setChunkIndex(chunkIndex++);
                        child.setContent(childPart);
                        child.setSectionNo(section.sectionNo);
                        child.setPageNo(section.pageNo);
                        drafts.add(child);
                    }
                }
            }
        }
        return drafts;
    }

    private List<Section> splitSections(List<ParsedBlockVO> blocks) {
        List<Section> sections = new ArrayList<>();
        Section current = new Section("封面", null);
        for (ParsedBlockVO block : blocks) {
            String text = StringUtils.trimToEmpty(block.getText());
            if (text.isEmpty()) {
                continue;
            }
            if ("HEADING".equals(block.getType()) && isSectionHeading(block)) {
                if (!current.lines.isEmpty()) {
                    sections.add(current);
                }
                current = new Section(StringUtils.defaultIfBlank(block.getSectionNo(), text), block.getPageNo());
            }
            if (current.pageNo == null) {
                current.pageNo = block.getPageNo();
            }
            current.lines.add(text);
            if (isChildBlock(block)) {
                current.childLines.add(text);
            }
        }
        if (!current.lines.isEmpty()) {
            sections.add(current);
        }
        return sections;
    }

    private boolean isSectionHeading(ParsedBlockVO block) {
        Integer level = block.getLevel();
        return level == null || level <= 2;
    }

    private boolean isChildBlock(ParsedBlockVO block) {
        String type = block.getType();
        return "CLAUSE".equals(type) || "TABLE_ROW".equals(type) || "PARAGRAPH".equals(type);
    }

    List<String> splitByLimit(String text, int maxTokens, int overlapTokens) {
        if (TokenEstimator.estimate(text) <= maxTokens) {
            return List.of(text);
        }
        String[] sentences = text.split("(?<=[。！？；\\n])");
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String sentence : sentences) {
            String piece = sentence.trim();
            if (piece.isEmpty()) {
                continue;
            }
            String candidate = current.isEmpty() ? piece : current + piece;
            if (TokenEstimator.estimate(candidate) <= maxTokens || current.isEmpty()) {
                current.setLength(0);
                current.append(candidate);
                continue;
            }
            parts.add(current.toString());
            String overlap = tailByTokens(current.toString(), overlapTokens);
            current.setLength(0);
            if (!overlap.isEmpty()) {
                current.append(overlap);
            }
            current.append(piece);
        }
        if (!current.isEmpty()) {
            parts.add(current.toString());
        }
        return parts.isEmpty() ? List.of(text) : parts;
    }

    private String tailByTokens(String text, int tokens) {
        if (tokens <= 0 || StringUtils.isBlank(text)) {
            return "";
        }
        int seen = 0;
        for (int i = text.length() - 1; i >= 0; i--) {
            seen += TokenEstimator.estimate(String.valueOf(text.charAt(i))) > 0 ? 1 : 0;
            if (seen >= tokens) {
                return text.substring(i).trim();
            }
        }
        return text;
    }

    private static class Section {
        private final String sectionNo;
        private Integer pageNo;
        private final List<String> lines = new ArrayList<>();
        private final List<String> childLines = new ArrayList<>();

        private Section(String sectionNo, Integer pageNo) {
            this.sectionNo = sectionNo;
            this.pageNo = pageNo;
        }
    }
}
