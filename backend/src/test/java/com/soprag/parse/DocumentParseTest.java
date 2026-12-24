package com.soprag.parse;

import com.soprag.config.ParseProperties;
import com.soprag.exception.BusinessException;
import com.soprag.model.vo.parse.ParsedBlockVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentParseTest {

    private final WordDocumentParser wordDocumentParser = new WordDocumentParser();

    private PdfDocumentParser pdfDocumentParser;

    @BeforeEach
    void setUp() {
        pdfDocumentParser = new PdfDocumentParser();
        ReflectionTestUtils.setField(pdfDocumentParser, "parseProperties", new ParseProperties());
        ReflectionTestUtils.setField(pdfDocumentParser, "ocrClient", new OcrClient() {
            @Override
            public boolean available() {
                return false;
            }

            @Override
            public String recognize(BufferedImage image) {
                return "";
            }
        });
    }

    @Test
    void parseWordSopKeepsHeadingTableAndRemovesHeaderNoise() {
        Path file = sample("SOP-WB-003_金线键合作业_2026v3.docx");
        ParsedDocumentVO result = wordDocumentParser.parse(file.toFile(), file.getFileName().toString());
        String text = result.getPlainText();
        assertTrue(text.contains("260±5"));
        assertTrue(text.contains("焊接温度"));
        assertTrue(text.contains("参数名：焊接温度") || text.contains("焊接温度：260"));
        assertTrue(result.getBlocks().stream().anyMatch(block -> "HEADING".equals(block.getType())));
        assertTrue(result.getBlocks().stream().anyMatch(block -> "TABLE_ROW".equals(block.getType())));
        assertFalse(text.contains("版本号水印"));
        assertTrue(result.getMetadata().get("documentCode").contains("SOP-WB-003"));
    }

    @Test
    void parsePdfSopKeepsMachineParamsAndDropsFooter() {
        Path file = sample("SOP-ET-001_PVD001机台刻蚀作业_2026v3.pdf");
        ParsedDocumentVO result = pdfDocumentParser.parse(file.toFile(), file.getFileName().toString());
        String text = result.getPlainText();
        assertTrue(text.contains("PVD001"));
        assertTrue(text.contains("350±10") || text.contains("350"));
        assertTrue(text.contains("ET-PVD001-QFN-V2"));
        assertFalse(text.contains("版本号水印"));
        assertTrue(result.getPageCount() != null && result.getPageCount() >= 3);
        assertTrue(result.getBlocks().stream().anyMatch(block -> "HEADING".equals(block.getType()) || "CLAUSE".equals(block.getType())));
        assertTrue(result.getBlocks().stream().map(ParsedBlockVO::getText).anyMatch(item -> item.contains("参数名：射频功率")));
        assertTrue(result.getBlocks().stream().map(ParsedBlockVO::getText)
                .anyMatch(item -> item.contains("参数名：程式名称") && item.contains("ET-PVD001-QFN-V2")));
    }

    @Test
    void scannedPdfWithoutOcrIsRejected() throws Exception {
        Path temp = Files.createTempFile("scanned-", ".pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(temp.toFile());
        }
        try {
            BusinessException exception = assertThrows(BusinessException.class,
                    () -> pdfDocumentParser.parse(temp.toFile(), "scanned.pdf"));
            assertTrue(exception.getMessage().contains("扫描件"));
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    @Test
    void ocrCleanerFixesBrokenLinesAndSymbols() {
        String cleaned = OcrTextCleaner.clean("焊接温\n度 26O±5°C\n第 1 页");
        assertTrue(cleaned.contains("焊接温度"));
        assertTrue(cleaned.contains("260±5℃"));
    }

    private Path sample(String fileName) {
        Path path = Path.of("..", "docs", "sop-samples", fileName).toAbsolutePath().normalize();
        if (!Files.exists(path)) {
            path = Path.of("docs", "sop-samples", fileName).toAbsolutePath().normalize();
        }
        assertTrue(Files.exists(path), "missing sample " + path);
        return path;
    }
}
