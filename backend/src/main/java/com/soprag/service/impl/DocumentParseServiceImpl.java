package com.soprag.service.impl;

import com.soprag.common.ErrorCode;
import com.soprag.config.ParseProperties;
import com.soprag.exception.BusinessException;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import com.soprag.parse.PdfDocumentParser;
import com.soprag.parse.WordDocumentParser;
import com.soprag.service.DocumentParseService;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Locale;

@Service
public class DocumentParseServiceImpl implements DocumentParseService {

    @Resource
    private ParseProperties parseProperties;

    @Resource
    private WordDocumentParser wordDocumentParser;

    @Resource
    private PdfDocumentParser pdfDocumentParser;

    @Override
    public ParsedDocumentVO parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请上传 SOP 文件");
        }
        String originalName = StringUtils.defaultIfBlank(file.getOriginalFilename(), "unknown");
        String suffix = suffixOf(originalName);
        if (!"docx".equals(suffix) && !"pdf".equals(suffix)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "仅支持 Word（.docx）和 PDF 文件");
        }
        long maxBytes = parseProperties.getMaxFileSizeMb() * 1024L * 1024L;
        if (file.getSize() > maxBytes) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件过大，单份 SOP 请控制在 30MB 以内");
        }
        File tempFile = null;
        try {
            tempFile = File.createTempFile("sop-parse-", "." + suffix);
            file.transferTo(tempFile);
            return parse(tempFile, originalName);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "文档解析失败");
        } finally {
            if (tempFile != null && tempFile.exists() && !tempFile.delete()) {
                tempFile.deleteOnExit();
            }
        }
    }

    @Override
    public ParsedDocumentVO parse(File file, String originalName) {
        if (file == null || !file.isFile()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请提供 SOP 文件");
        }
        String fileName = StringUtils.defaultIfBlank(originalName, file.getName());
        String suffix = suffixOf(fileName);
        if (!"docx".equals(suffix) && !"pdf".equals(suffix)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "仅支持 Word（.docx）和 PDF 文件");
        }
        long maxBytes = parseProperties.getMaxFileSizeMb() * 1024L * 1024L;
        if (file.length() > maxBytes) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件过大，单份 SOP 请控制在 30MB 以内");
        }
        try {
            validateMagic(file, suffix);
            if ("docx".equals(suffix)) {
                return wordDocumentParser.parse(file, fileName);
            }
            return pdfDocumentParser.parse(file, fileName);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "文档解析失败");
        }
    }

    private String suffixOf(String fileName) {
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    private void validateMagic(File file, String suffix) throws Exception {
        byte[] header = new byte[5];
        try (InputStream inputStream = Files.newInputStream(file.toPath())) {
            int read = inputStream.read(header);
            if (read < 4) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件内容无效");
            }
        }
        if ("pdf".equals(suffix)) {
            String magic = new String(header, 0, 4);
            if (!magic.startsWith("%PDF")) {
                throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件内容不是有效 PDF");
            }
            return;
        }
        if (header[0] != 'P' || header[1] != 'K') {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件内容不是有效 Word 文档");
        }
    }
}
