package com.soprag.parse;

import com.soprag.common.ErrorCode;
import com.soprag.exception.BusinessException;
import com.soprag.model.vo.parse.ParsedBlockVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.xwpf.usermodel.BodyElementType;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFPicture;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class WordDocumentParser {

    private static final Pattern CLAUSE = Pattern.compile("^\\d+(?:\\.\\d+)+\\s+.*");

    public ParsedDocumentVO parse(File file, String originalName) {
        ParsedDocumentVO document = new ParsedDocumentVO();
        document.setFileName(originalName);
        document.setFileType("docx");
        document.setPageCount(null);
        int skippedImages = 0;
        try (FileInputStream inputStream = new FileInputStream(file);
             XWPFDocument word = new XWPFDocument(inputStream)) {
            for (IBodyElement element : word.getBodyElements()) {
                if (element.getElementType() == BodyElementType.PARAGRAPH) {
                    XWPFParagraph paragraph = (XWPFParagraph) element;
                    skippedImages += countPictures(paragraph);
                    appendParagraph(document, paragraph);
                } else if (element.getElementType() == BodyElementType.TABLE) {
                    appendTable(document, (XWPFTable) element);
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "Word 解析失败");
        }
        document.setSkippedImageCount(skippedImages);
        if (skippedImages > 0) {
            document.getWarnings().add("文档中的图片已跳过，当前版本不做多模态处理");
        }
        ParsedDocumentFactory.fillMetadata(document);
        return document;
    }

    private void appendParagraph(ParsedDocumentVO document, XWPFParagraph paragraph) {
        String text = ParseCleaner.normalize(paragraph.getText());
        if (ParseCleaner.isNoiseLine(text)) {
            return;
        }
        int headingLevel = headingLevel(paragraph);
        if (headingLevel > 0) {
            document.getBlocks().add(ParsedDocumentFactory.block("HEADING", headingLevel, null, text));
            return;
        }
        if (CLAUSE.matcher(text).matches()) {
            document.getBlocks().add(ParsedDocumentFactory.block("CLAUSE", null, null, text));
            return;
        }
        document.getBlocks().add(ParsedDocumentFactory.block("PARAGRAPH", null, null, text));
    }

    private void appendTable(ParsedDocumentVO document, XWPFTable table) {
        List<XWPFTableRow> rows = table.getRows();
        if (rows == null || rows.isEmpty()) {
            return;
        }
        List<String> headers = readRow(rows.get(0));
        boolean headerLike = TableTextConverter.isHeaderRow(headers);
        int start = headerLike ? 1 : 0;
        if (!headerLike) {
            headers = defaultHeaders(headers.size());
        }
        if (rows.size() == 1) {
            String sentence = TableTextConverter.toSentence(headers, headers);
            if (StringUtils.isNotBlank(sentence)) {
                ParsedBlockVO block = ParsedDocumentFactory.block("TABLE_ROW", null, null, sentence);
                block.setCells(headers);
                document.getBlocks().add(block);
            }
            return;
        }
        for (int i = start; i < rows.size(); i++) {
            List<String> cells = readRow(rows.get(i));
            if (cells.stream().allMatch(ParseCleaner::isBlank)) {
                continue;
            }
            String sentence = TableTextConverter.toSentence(headers, cells);
            if (ParseCleaner.isBlank(sentence)) {
                continue;
            }
            ParsedBlockVO block = ParsedDocumentFactory.block("TABLE_ROW", null, null, sentence);
            block.setCells(cells);
            document.getBlocks().add(block);
        }
    }

    private List<String> readRow(XWPFTableRow row) {
        List<String> cells = new ArrayList<>();
        for (XWPFTableCell cell : row.getTableCells()) {
            cells.add(ParseCleaner.normalize(cell.getText()));
        }
        return cells;
    }

    private List<String> defaultHeaders(int size) {
        List<String> headers = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            headers.add("列" + (i + 1));
        }
        return headers;
    }

    private int headingLevel(XWPFParagraph paragraph) {
        String style = StringUtils.defaultString(paragraph.getStyle()) + " " + StringUtils.defaultString(paragraph.getStyleID());
        String lower = style.toLowerCase();
        if (lower.contains("heading1") || lower.contains("标题 1") || lower.contains("标题1") || "1".equals(paragraph.getStyleID())) {
            return 1;
        }
        if (lower.contains("heading2") || lower.contains("标题 2") || lower.contains("标题2") || "2".equals(paragraph.getStyleID())) {
            return 2;
        }
        if (lower.contains("heading3") || lower.contains("标题 3") || lower.contains("标题3") || "3".equals(paragraph.getStyleID())) {
            return 3;
        }
        try {
            if (paragraph.getCTP() != null
                    && paragraph.getCTP().getPPr() != null
                    && paragraph.getCTP().getPPr().getOutlineLvl() != null
                    && paragraph.getCTP().getPPr().getOutlineLvl().getVal() != null) {
                return paragraph.getCTP().getPPr().getOutlineLvl().getVal().intValue() + 1;
            }
        } catch (Exception ignored) {
            return 0;
        }
        return 0;
    }

    private int countPictures(XWPFParagraph paragraph) {
        int count = 0;
        for (XWPFRun run : paragraph.getRuns()) {
            List<XWPFPicture> pictures = run.getEmbeddedPictures();
            if (pictures != null) {
                count += pictures.size();
            }
        }
        return count;
    }
}
