package com.soprag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.plugins.pagination.PageDTO;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.common.ErrorCode;
import com.soprag.exception.BusinessException;
import com.soprag.mapper.DocumentMapper;
import com.soprag.model.dto.document.DocumentQueryRequest;
import com.soprag.model.entity.Document;
import com.soprag.model.entity.DocumentBlock;
import com.soprag.model.entity.User;
import com.soprag.model.vo.DocumentVO;
import com.soprag.model.vo.parse.ParsedBlockVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import com.soprag.service.DocumentBlockService;
import com.soprag.service.DocumentParseService;
import com.soprag.service.DocumentPermissionService;
import com.soprag.service.DocumentService;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DocumentServiceImpl extends ServiceImpl<DocumentMapper, Document> implements DocumentService {

    private static final TypeReference<Map<String, String>> METADATA_TYPE = new TypeReference<>() {
    };

    private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
    };

    @Resource
    private DocumentParseService documentParseService;

    @Resource
    private DocumentBlockService documentBlockService;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private DocumentPermissionService documentPermissionService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ParsedDocumentVO parseAndSave(MultipartFile file, User loginUser) {
        ParsedDocumentVO parsed = documentParseService.parse(file);
        return saveParsed(parsed, file.getSize(), loginUser, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ParsedDocumentVO parseAndSaveFile(File file, String originalName, User loginUser) {
        ParsedDocumentVO parsed = documentParseService.parse(file, originalName);
        return saveParsed(parsed, file.length(), loginUser, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ParsedDocumentVO replaceFromFile(long documentId, File file, String originalName, User loginUser) {
        Document existing = this.getById(documentId);
        if (existing == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        }
        ParsedDocumentVO parsed = documentParseService.parse(file, originalName);
        documentBlockService.remove(new LambdaQueryWrapper<DocumentBlock>().eq(DocumentBlock::getDocumentId, documentId));
        jdbcTemplate.update("DELETE FROM document_chunk WHERE \"documentId\" = ?", documentId);
        return saveParsed(parsed, file.length(), loginUser, existing);
    }

    private ParsedDocumentVO saveParsed(ParsedDocumentVO parsed, long fileSize, User loginUser, Document existing) {
        Document document = existing == null ? new Document() : existing;
        document.setFileName(parsed.getFileName());
        document.setFileType(parsed.getFileType());
        document.setFileSize(fileSize);
        document.setDocumentCode(parsed.getMetadata().get("documentCode"));
        document.setTitle(parsed.getMetadata().get("title"));
        document.setVersion(parsed.getMetadata().get("version"));
        document.setPageCount(parsed.getPageCount());
        document.setScanned(Boolean.TRUE.equals(parsed.getScanned()) ? 1 : 0);
        document.setOcrUsed(Boolean.TRUE.equals(parsed.getOcrUsed()) ? 1 : 0);
        document.setSkippedImageCount(parsed.getSkippedImageCount() == null ? 0 : parsed.getSkippedImageCount());
        document.setBlockCount(parsed.getBlocks() == null ? 0 : parsed.getBlocks().size());
        document.setMetadata(writeJson(parsed.getMetadata()));
        document.setWarnings(writeJson(parsed.getWarnings()));
        document.setPlainText(parsed.getPlainText());
        if (loginUser != null) {
            document.setUserId(loginUser.getId());
        }
        boolean saved = existing == null ? this.save(document) : this.updateById(document);
        if (!saved || document.getId() == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "解析结果保存失败");
        }
        saveBlocks(document.getId(), parsed.getBlocks());
        documentPermissionService.grantDefaultRoles(document.getId(), document.getDocumentCode(), existing == null);
        Document stored = this.getById(document.getId());
        parsed.setId(document.getId());
        parsed.setFileSize(fileSize);
        if (stored != null) {
            parsed.setCreateTime(stored.getCreateTime());
        }
        return parsed;
    }

    @Override
    public ParsedDocumentVO getParsedDocument(long id) {
        return getParsedDocument(id, null);
    }

    @Override
    public ParsedDocumentVO getParsedDocument(long id, User loginUser) {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Document document = this.getById(id);
        if (document == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        }
        if (loginUser != null && !documentPermissionService.canAccess(loginUser, id)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "没有该文档的查看权限");
        }
        List<DocumentBlock> blocks = documentBlockService.list(new LambdaQueryWrapper<DocumentBlock>()
                .eq(DocumentBlock::getDocumentId, id)
                .orderByAsc(DocumentBlock::getSortNo)
                .orderByAsc(DocumentBlock::getId));
        return toParsedVO(document, blocks);
    }

    @Override
    public Page<DocumentVO> listDocumentByPage(DocumentQueryRequest queryRequest) {
        return listDocumentByPage(queryRequest, null);
    }

    @Override
    public Page<DocumentVO> listDocumentByPage(DocumentQueryRequest queryRequest, User loginUser) {
        long current = 1;
        long size = 10;
        if (queryRequest != null) {
            current = Math.max(queryRequest.getCurrent(), 1);
            size = queryRequest.getPageSize() <= 0 ? 10 : Math.min(queryRequest.getPageSize(), 50);
        }
        LambdaQueryWrapper<Document> wrapper = new LambdaQueryWrapper<>();
        if (loginUser != null && !documentPermissionService.isAdmin(loginUser)) {
            List<Long> visibleIds = documentPermissionService.listVisibleDocumentIds(loginUser);
            if (visibleIds == null || visibleIds.isEmpty()) {
                Page<DocumentVO> empty = new PageDTO<>(current, size, 0);
                empty.setRecords(List.of());
                return empty;
            }
            wrapper.in(Document::getId, visibleIds);
        }
        wrapper.select(
                Document::getId,
                Document::getFileName,
                Document::getFileType,
                Document::getFileSize,
                Document::getDocumentCode,
                Document::getTitle,
                Document::getVersion,
                Document::getPageCount,
                Document::getScanned,
                Document::getOcrUsed,
                Document::getSkippedImageCount,
                Document::getBlockCount,
                Document::getVectorStatus,
                Document::getChunkCount,
                Document::getVectorizedAt,
                Document::getFileHash,
                Document::getUpdateMessage,
                Document::getCreateTime
        );
        if (queryRequest != null) {
            String keyword = StringUtils.trimToEmpty(queryRequest.getKeyword());
            if (StringUtils.isNotBlank(keyword)) {
                wrapper.and(item -> item.like(Document::getFileName, keyword)
                        .or()
                        .like(Document::getDocumentCode, keyword)
                        .or()
                        .like(Document::getTitle, keyword));
            }
            if (StringUtils.isNotBlank(queryRequest.getFileType())) {
                wrapper.eq(Document::getFileType, queryRequest.getFileType().trim().toLowerCase());
            }
        }
        wrapper.orderByDesc(Document::getCreateTime).orderByDesc(Document::getId);
        Page<Document> page = this.page(new Page<>(current, size), wrapper);
        Page<DocumentVO> voPage = new PageDTO<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(page.getRecords().stream().map(this::toDocumentVO).collect(Collectors.toList()));
        return voPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteDocument(long id) {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Document document = this.getById(id);
        if (document == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        }
        documentBlockService.remove(new LambdaQueryWrapper<DocumentBlock>().eq(DocumentBlock::getDocumentId, id));
        jdbcTemplate.update("UPDATE document_chunk SET \"isDelete\" = 1 WHERE \"documentId\" = ?", id);
        documentPermissionService.deleteByDocumentId(id);
        return this.removeById(id);
    }

    @Override
    public void updateAcl(long id, List<String> jobRoles) {
        documentPermissionService.replaceJobRoles(id, jobRoles);
    }

    private void saveBlocks(Long documentId, List<ParsedBlockVO> blocks) {
        if (blocks == null || blocks.isEmpty()) {
            return;
        }
        List<DocumentBlock> entities = new ArrayList<>(blocks.size());
        for (int i = 0; i < blocks.size(); i++) {
            ParsedBlockVO block = blocks.get(i);
            DocumentBlock entity = new DocumentBlock();
            entity.setDocumentId(documentId);
            entity.setSortNo(i);
            entity.setType(block.getType());
            entity.setLevel(block.getLevel());
            entity.setPageNo(block.getPageNo());
            entity.setSectionNo(block.getSectionNo());
            entity.setText(block.getText());
            entity.setCells(writeJson(block.getCells() == null ? List.of() : block.getCells()));
            entities.add(entity);
        }
        boolean saved = documentBlockService.saveBatch(entities, 100);
        if (!saved) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "解析结构块保存失败");
        }
    }

    private ParsedDocumentVO toParsedVO(Document document, List<DocumentBlock> blocks) {
        ParsedDocumentVO vo = new ParsedDocumentVO();
        vo.setId(document.getId());
        vo.setFileName(document.getFileName());
        vo.setFileType(document.getFileType());
        vo.setFileSize(document.getFileSize());
        vo.setPageCount(document.getPageCount());
        vo.setScanned(document.getScanned() != null && document.getScanned() == 1);
        vo.setOcrUsed(document.getOcrUsed() != null && document.getOcrUsed() == 1);
        vo.setSkippedImageCount(document.getSkippedImageCount());
        vo.setMetadata(readJson(document.getMetadata(), METADATA_TYPE, new LinkedHashMap<>()));
        vo.setWarnings(readJson(document.getWarnings(), STRING_LIST_TYPE, new ArrayList<>()));
        vo.setPlainText(document.getPlainText());
        vo.setCreateTime(document.getCreateTime());
        vo.setVectorStatus(document.getVectorStatus());
        vo.setChunkCount(document.getChunkCount());
        vo.setVectorizedAt(document.getVectorizedAt());
        List<ParsedBlockVO> parsedBlocks = new ArrayList<>();
        for (DocumentBlock block : blocks) {
            ParsedBlockVO item = new ParsedBlockVO();
            item.setType(block.getType());
            item.setLevel(block.getLevel());
            item.setPageNo(block.getPageNo());
            item.setSectionNo(block.getSectionNo());
            item.setText(block.getText());
            item.setCells(readJson(block.getCells(), STRING_LIST_TYPE, new ArrayList<>()));
            parsedBlocks.add(item);
        }
        vo.setBlocks(parsedBlocks);
        return vo;
    }

    private DocumentVO toDocumentVO(Document document) {
        DocumentVO vo = new DocumentVO();
        vo.setId(document.getId());
        vo.setFileName(document.getFileName());
        vo.setFileType(document.getFileType());
        vo.setFileSize(document.getFileSize());
        vo.setDocumentCode(document.getDocumentCode());
        vo.setTitle(document.getTitle());
        vo.setVersion(document.getVersion());
        vo.setPageCount(document.getPageCount());
        vo.setScanned(document.getScanned() != null && document.getScanned() == 1);
        vo.setOcrUsed(document.getOcrUsed() != null && document.getOcrUsed() == 1);
        vo.setSkippedImageCount(document.getSkippedImageCount());
        vo.setBlockCount(document.getBlockCount());
        vo.setVectorStatus(document.getVectorStatus());
        vo.setChunkCount(document.getChunkCount());
        vo.setVectorizedAt(document.getVectorizedAt());
        vo.setFileHash(document.getFileHash());
        vo.setUpdateMessage(document.getUpdateMessage());
        vo.setCreateTime(document.getCreateTime());
        vo.setJobRoles(documentPermissionService.listJobRoles(document.getId()));
        return vo;
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value == null ? List.of() : value);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "文档结果保存失败");
        }
    }

    private <T> T readJson(String json, TypeReference<T> type, T fallback) {
        if (StringUtils.isBlank(json)) {
            return fallback;
        }
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            return fallback;
        }
    }
}
