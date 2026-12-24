package com.soprag.parse;

import com.soprag.common.ErrorCode;
import com.soprag.config.ParseProperties;
import com.soprag.exception.BusinessException;
import com.soprag.model.vo.parse.ParsedBlockVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.springframework.stereotype.Component;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

@Component
public class PdfDocumentParser {

    private static final Pattern CLAUSE = Pattern.compile("^\\d+(?:\\.\\d+){2,}\\s*\\S.*");
    private static final Pattern HEADING = Pattern.compile("^\\d+(?:\\.\\d+){0,2}\\s*\\S.*");

    @Resource
    private ParseProperties parseProperties;

    @Resource
    private OcrClient ocrClient;

    public ParsedDocumentVO parse(File file, String originalName) {
        ParsedDocumentVO document = new ParsedDocumentVO();
        document.setFileName(originalName);
        document.setFileType("pdf");
        try (PDDocument pdf = Loader.loadPDF(file)) {
            int pageCount = pdf.getNumberOfPages();
            document.setPageCount(pageCount);
            PDFRenderer renderer = null;
            boolean anyScanned = false;
            boolean anyOcr = false;
            int batchSize = Math.max(parseProperties.getPdfPageBatchSize(), 1);
            for (int start = 1; start <= pageCount; start += batchSize) {
                int end = Math.min(pageCount, start + batchSize - 1);
                for (int pageNo = start; pageNo <= end; pageNo++) {
                    String pageText = extractPageText(pdf, pageNo);
                    boolean scanned = isScannedPage(pageText);
                    List<Line> lines;
                    if (scanned) {
                        anyScanned = true;
                        if (renderer == null) {
                            renderer = new PDFRenderer(pdf);
                        }
                        lines = ocrPage(renderer, pageNo);
                        anyOcr = true;
                    } else {
                        lines = extractPageLines(pdf, pageNo);
                    }
                    appendLines(document, lines, pageNo);
                }
            }
            document.setScanned(anyScanned);
            document.setOcrUsed(anyOcr);
            if (document.getBlocks().stream().anyMatch(block -> "TABLE_ROW".equals(block.getType()))) {
                document.getWarnings().add("PDF 表格按文本坐标还原，准确率低于 Word，入库前建议人工核查");
            }
            if (anyScanned) {
                document.getWarnings().add("检测到扫描页，已走 OCR 并完成文本清洗");
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "PDF 解析失败");
        }
        ParsedDocumentFactory.fillMetadata(document);
        return document;
    }

    private String extractPageText(PDDocument pdf, int pageNo) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(pageNo);
        stripper.setEndPage(pageNo);
        stripper.setSortByPosition(true);
        return ParseCleaner.normalize(stripper.getText(pdf));
    }

    private boolean isScannedPage(String pageText) {
        String text = ParseCleaner.normalize(pageText).replace(" ", "");
        return text.length() < parseProperties.getScannedCharThreshold();
    }

    private List<Line> ocrPage(PDFRenderer renderer, int pageNo) throws IOException {
        if (!ocrClient.available()) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "检测到扫描件 PDF，当前未配置 OCR 服务");
        }
        BufferedImage image = renderer.renderImageWithDPI(pageNo - 1, 150, ImageType.RGB);
        String raw = ocrClient.recognize(image);
        String cleaned = OcrTextCleaner.clean(raw);
        List<Line> lines = new ArrayList<>();
        for (String row : cleaned.split("\\n")) {
            String text = ParseCleaner.normalize(row);
            if (!ParseCleaner.isNoiseLine(text)) {
                lines.add(Line.textLine(text));
            }
        }
        return lines;
    }

    private List<Line> extractPageLines(PDDocument pdf, int pageNo) throws IOException {
        PDPage page = pdf.getPage(pageNo - 1);
        PDRectangle box = page.getMediaBox();
        float pageHeight = box.getHeight();
        PositionStripper stripper = new PositionStripper();
        stripper.setStartPage(pageNo);
        stripper.setEndPage(pageNo);
        stripper.getText(pdf);
        List<Glyph> glyphs = new ArrayList<>();
        for (Glyph glyph : stripper.glyphs) {
            if (glyph.y < parseProperties.getPdfHeaderMargin()) {
                continue;
            }
            if (glyph.y > pageHeight - parseProperties.getPdfFooterMargin()) {
                continue;
            }
            glyphs.add(glyph);
        }
        return groupLines(glyphs);
    }

    private List<Line> groupLines(List<Glyph> glyphs) {
        glyphs.sort(Comparator.comparingDouble((Glyph g) -> g.y).thenComparingDouble(g -> g.x));
        List<Line> lines = new ArrayList<>();
        Line current = null;
        for (Glyph glyph : glyphs) {
            if (current == null || Math.abs(glyph.y - current.y) > 3.2f) {
                current = new Line();
                current.y = glyph.y;
                lines.add(current);
            }
            current.glyphs.add(glyph);
        }
        for (Line line : lines) {
            line.glyphs.sort(Comparator.comparingDouble(g -> g.x));
            line.cells = splitCells(line.glyphs);
            line.text = ParseCleaner.normalize(joinGlyphs(line.glyphs));
            line.cellStarts = cellStarts(line.glyphs);
        }
        lines.removeIf(line -> ParseCleaner.isNoiseLine(line.text));
        return lines;
    }

    private List<String> splitCells(List<Glyph> glyphs) {
        List<String> cells = new ArrayList<>();
        if (glyphs.isEmpty()) {
            return cells;
        }
        StringBuilder current = new StringBuilder();
        Glyph prev = glyphs.get(0);
        current.append(prev.unicode);
        for (int i = 1; i < glyphs.size(); i++) {
            Glyph glyph = glyphs.get(i);
            float gap = glyph.x - (prev.x + prev.width);
            float threshold = Math.max(14f, prev.width * 2.4f);
            if (gap > threshold) {
                String cell = ParseCleaner.normalize(current.toString());
                if (StringUtils.isNotBlank(cell)) {
                    cells.add(cell);
                }
                current.setLength(0);
            }
            current.append(glyph.unicode);
            prev = glyph;
        }
        String last = ParseCleaner.normalize(current.toString());
        if (StringUtils.isNotBlank(last)) {
            cells.add(last);
        }
        return cells;
    }

    private String joinGlyphs(List<Glyph> glyphs) {
        StringBuilder builder = new StringBuilder();
        Glyph prev = null;
        for (Glyph glyph : glyphs) {
            if (prev != null) {
                float gap = glyph.x - (prev.x + prev.width);
                if (gap > 1.6f) {
                    builder.append(' ');
                }
            }
            builder.append(glyph.unicode);
            prev = glyph;
        }
        return builder.toString();
    }

    private List<Float> cellStarts(List<Glyph> glyphs) {
        List<Float> starts = new ArrayList<>();
        if (glyphs.isEmpty()) {
            return starts;
        }
        starts.add(glyphs.get(0).x);
        Glyph prev = glyphs.get(0);
        for (int i = 1; i < glyphs.size(); i++) {
            Glyph glyph = glyphs.get(i);
            float gap = glyph.x - (prev.x + prev.width);
            float threshold = Math.max(14f, prev.width * 2.4f);
            if (gap > threshold) {
                starts.add(glyph.x);
            }
            prev = glyph;
        }
        return starts;
    }

    private void appendLines(ParsedDocumentVO document, List<Line> lines, int pageNo) {
        int index = 0;
        while (index < lines.size()) {
            Line line = lines.get(index);
            if (isTableLine(line)) {
                int end = index;
                while (end + 1 < lines.size()) {
                    Line next = lines.get(end + 1);
                    boolean nextTable = isTableLine(next) && similarColumns(line, next);
                    boolean wrapped = isWrappedContinuation(next, line);
                    if (!nextTable && !wrapped) {
                        break;
                    }
                    end++;
                }
                if (end > index) {
                    appendTable(document, lines.subList(index, end + 1), pageNo);
                    index = end + 1;
                    continue;
                }
            }
            appendTextLine(document, line.text, pageNo);
            index++;
        }
        mergeWrappedBlocks(document, pageNo);
    }

    private boolean isTableLine(Line line) {
        return line.cells.size() >= 2;
    }

    private boolean isWrappedContinuation(Line next, Line tableLine) {
        if (next.glyphs.isEmpty() || tableLine.cellStarts.isEmpty()) {
            return false;
        }
        if (HEADING.matcher(next.text).matches() || CLAUSE.matcher(next.text).matches()) {
            return false;
        }
        return next.text.length() <= 24 && next.glyphs.get(0).x > tableLine.cellStarts.get(0) + 24f;
    }

    private boolean similarColumns(Line left, Line right) {
        if (Math.abs(left.cells.size() - right.cells.size()) > 1) {
            return false;
        }
        return Math.abs(left.cellStarts.get(0) - right.cellStarts.get(0)) < 18f;
    }

    private void appendTable(ParsedDocumentVO document, List<Line> tableLines, int pageNo) {
        List<Float> columnStarts = new ArrayList<>(tableLines.get(0).cellStarts);
        List<String> headers = rebuildCells(tableLines.get(0), columnStarts);
        boolean headerLike = TableTextConverter.isHeaderRow(headers);
        int start = headerLike ? 1 : 0;
        if (!headerLike) {
            headers = defaultHeaders(Math.max(headers.size(), columnStarts.size()));
            start = 0;
        }
        List<List<String>> rows = new ArrayList<>();
        for (int i = start; i < tableLines.size(); i++) {
            Line line = tableLines.get(i);
            List<String> cells = rebuildCells(line, columnStarts);
            if (!rows.isEmpty() && isWrappedTableLine(line, columnStarts, headers.size())) {
                mergeWrappedRow(rows.get(rows.size() - 1), cells);
            } else {
                rows.add(cells);
            }
        }
        for (List<String> cells : rows) {
            String sentence = TableTextConverter.toSentence(headers, cells);
            if (ParseCleaner.isBlank(sentence)) {
                continue;
            }
            ParsedBlockVO block = ParsedDocumentFactory.block("TABLE_ROW", null, pageNo, sentence);
            block.setCells(cells);
            document.getBlocks().add(block);
        }
    }

    private boolean isWrappedTableLine(Line line, List<Float> columnStarts, int headerSize) {
        if (columnStarts.isEmpty() || line.glyphs.isEmpty()) {
            return false;
        }
        float firstX = line.glyphs.get(0).x;
        boolean shortLine = line.text.length() <= 24;
        boolean startsLate = firstX > columnStarts.get(0) + 24f;
        boolean fewerCells = line.cells.size() < headerSize;
        return shortLine && (startsLate || (fewerCells && firstX > columnStarts.get(0) + 12f));
    }

    private void mergeWrappedRow(List<String> previous, List<String> current) {
        int size = Math.max(previous.size(), current.size());
        while (previous.size() < size) {
            previous.add("");
        }
        for (int i = 0; i < current.size(); i++) {
            if (ParseCleaner.isBlank(current.get(i))) {
                continue;
            }
            String old = previous.get(i);
            previous.set(i, ParseCleaner.isBlank(old) ? current.get(i) : old + current.get(i));
        }
    }

    private List<String> rebuildCells(Line line, List<Float> columnStarts) {
        if (columnStarts.isEmpty()) {
            return TableTextConverter.cleanCells(line.cells);
        }
        List<StringBuilder> builders = new ArrayList<>();
        for (int i = 0; i < columnStarts.size(); i++) {
            builders.add(new StringBuilder());
        }
        for (Glyph glyph : line.glyphs) {
            int column = 0;
            for (int i = 0; i < columnStarts.size(); i++) {
                if (glyph.x + 1 >= columnStarts.get(i) - 4) {
                    column = i;
                }
            }
            builders.get(column).append(glyph.unicode);
        }
        List<String> cells = new ArrayList<>();
        for (StringBuilder builder : builders) {
            cells.add(ParseCleaner.normalize(builder.toString()));
        }
        return cells;
    }

    private void mergeWrappedBlocks(ParsedDocumentVO document, int pageNo) {
        List<ParsedBlockVO> blocks = document.getBlocks();
        for (int i = blocks.size() - 1; i > 0; i--) {
            ParsedBlockVO current = blocks.get(i);
            ParsedBlockVO previous = blocks.get(i - 1);
            if (!pageNoEquals(current, pageNo) || !pageNoEquals(previous, pageNo)) {
                continue;
            }
            if (!"PARAGRAPH".equals(current.getType()) && !"CLAUSE".equals(current.getType())) {
                continue;
            }
            if (!"PARAGRAPH".equals(previous.getType()) && !"CLAUSE".equals(previous.getType())) {
                continue;
            }
            String prevText = previous.getText();
            String currText = current.getText();
            if (ParseCleaner.isBlank(prevText) || ParseCleaner.isBlank(currText)) {
                continue;
            }
            if (HEADING.matcher(currText).matches() || CLAUSE.matcher(currText).matches()) {
                continue;
            }
            if (prevText.length() < 28 || prevText.matches(".*[。！？；;：:]$")) {
                continue;
            }
            String joiner = needsSpace(prevText, currText) ? " " : "";
            previous.setText(prevText + joiner + currText);
            blocks.remove(i);
        }
    }

    private boolean pageNoEquals(ParsedBlockVO block, int pageNo) {
        return block.getPageNo() != null && block.getPageNo() == pageNo;
    }

    private boolean needsSpace(String left, String right) {
        char a = left.charAt(left.length() - 1);
        char b = right.charAt(0);
        return isAsciiWord(a) && isAsciiWord(b);
    }

    private boolean isAsciiWord(char ch) {
        return (ch >= '0' && ch <= '9') || (ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z');
    }

    private void appendTextLine(ParsedDocumentVO document, String text, int pageNo) {
        if (ParseCleaner.isNoiseLine(text)) {
            return;
        }
        if (CLAUSE.matcher(text).matches()) {
            document.getBlocks().add(ParsedDocumentFactory.block("CLAUSE", null, pageNo, text));
            return;
        }
        if (HEADING.matcher(text).matches() && text.length() <= 48) {
            int level = text.matches("^\\d+\\.\\d+.*") ? 2 : 1;
            document.getBlocks().add(ParsedDocumentFactory.block("HEADING", level, pageNo, text));
            return;
        }
        document.getBlocks().add(ParsedDocumentFactory.block("PARAGRAPH", null, pageNo, text));
    }

    private List<String> defaultHeaders(int size) {
        List<String> headers = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            headers.add("列" + (i + 1));
        }
        return headers;
    }

    private static class PositionStripper extends PDFTextStripper {
        private final List<Glyph> glyphs = new ArrayList<>();

        private PositionStripper() throws IOException {
            setSortByPosition(true);
        }

        @Override
        protected void writeString(String text, List<TextPosition> textPositions) {
            for (TextPosition position : textPositions) {
                String unicode = position.getUnicode();
                if (StringUtils.isBlank(unicode)) {
                    continue;
                }
                Glyph glyph = new Glyph();
                glyph.unicode = unicode;
                glyph.x = position.getXDirAdj();
                glyph.y = position.getYDirAdj();
                glyph.width = position.getWidthDirAdj();
                glyphs.add(glyph);
            }
        }
    }

    private static class Glyph {
        private String unicode;
        private float x;
        private float y;
        private float width;
    }

    private static class Line {
        private float y;
        private String text = "";
        private List<Glyph> glyphs = new ArrayList<>();
        private List<String> cells = new ArrayList<>();
        private List<Float> cellStarts = new ArrayList<>();

        private static Line textLine(String text) {
            Line line = new Line();
            line.text = text;
            line.cells = List.of(text);
            return line;
        }
    }
}
