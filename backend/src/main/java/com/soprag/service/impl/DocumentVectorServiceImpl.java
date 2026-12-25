package com.soprag.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.chunk.ChunkDraft;
import com.soprag.chunk.ParentChildChunker;
import com.soprag.common.ErrorCode;
import com.soprag.embed.BgeM3Client;
import com.soprag.embed.DualEmbedding;
import com.soprag.exception.BusinessException;
import com.soprag.model.entity.Document;
import com.soprag.model.entity.User;
import com.soprag.model.vo.VectorizeResultVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import com.soprag.service.DocumentService;
import com.soprag.service.DocumentVectorService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DocumentVectorServiceImpl implements DocumentVectorService {

    @Resource
    private DocumentService documentService;

    @Resource
    private ParentChildChunker parentChildChunker;

    @Resource
    private BgeM3Client bgeM3Client;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Override
    public ParsedDocumentVO ingest(MultipartFile file, User loginUser) {
        ParsedDocumentVO parsed = documentService.parseAndSave(file, loginUser);
        if (parsed.getId() == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "解析结果保存失败");
        }
        vectorize(parsed.getId());
        return documentService.getParsedDocument(parsed.getId());
    }

    @Override
    public ParsedDocumentVO ingestFile(File file, String originalName, User loginUser) {
        ParsedDocumentVO parsed = documentService.parseAndSaveFile(file, originalName, loginUser);
        if (parsed.getId() == null) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "解析结果保存失败");
        }
        vectorize(parsed.getId());
        return documentService.getParsedDocument(parsed.getId());
    }

    @Override
    public ParsedDocumentVO replaceAndVectorize(long documentId, File file, String originalName, User loginUser) {
        ParsedDocumentVO parsed = documentService.replaceFromFile(documentId, file, originalName, loginUser);
        vectorize(parsed.getId());
        return documentService.getParsedDocument(parsed.getId());
    }

    @Override
    public VectorizeResultVO vectorize(long documentId) {
        Document document = documentService.getById(documentId);
        if (document == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "文档不存在");
        }
        markStatus(documentId, "processing", document.getChunkCount(), null);
        try {
            ParsedDocumentVO parsed = documentService.getParsedDocument(documentId);
            List<ChunkDraft> drafts = parentChildChunker.chunk(parsed.getBlocks());
            if (drafts.isEmpty()) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "没有可切分的文档内容");
            }
            List<String> childTexts = drafts.stream()
                    .filter(item -> !item.isParent())
                    .map(ChunkDraft::getContent)
                    .toList();
            List<DualEmbedding> embeddings = bgeM3Client.embed(childTexts);
            if (embeddings.size() != childTexts.size()) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "向量数量和子块数量不一致");
            }
            int[] counts = transactionTemplate.execute(status -> persistChunks(documentId, parsed, drafts, embeddings));
            if (counts == null) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "向量入库失败");
            }
            markStatus(documentId, "ready", drafts.size(), Timestamp.from(Instant.now()));
            VectorizeResultVO result = new VectorizeResultVO();
            result.setDocumentId(documentId);
            result.setDocumentCode(document.getDocumentCode());
            result.setVectorStatus("ready");
            result.setParentCount(counts[0]);
            result.setChildCount(counts[1]);
            result.setChunkCount(drafts.size());
            return result;
        } catch (RuntimeException e) {
            markStatus(documentId, "failed", 0, null);
            throw e;
        }
    }

    private int[] persistChunks(long documentId, ParsedDocumentVO parsed, List<ChunkDraft> drafts, List<DualEmbedding> embeddings) {
        jdbcTemplate.update("DELETE FROM document_chunk WHERE \"documentId\" = ?", documentId);
        Map<Integer, Long> parentIds = new LinkedHashMap<>();
        int parentCount = 0;
        int childCount = 0;
        int childCursor = 0;
        String metadata = writeMetadata(parsed);
        String version = parsed.getMetadata() == null ? null : parsed.getMetadata().get("version");
        for (int i = 0; i < drafts.size(); i++) {
            ChunkDraft draft = drafts.get(i);
            if (draft.isParent()) {
                Long parentId = insertChunk(documentId, null, true, draft, metadata, version, null);
                parentIds.put(i, parentId);
                parentCount++;
            } else {
                Long parentId = parentIds.get(draft.getParentIndex());
                insertChunk(documentId, parentId, false, draft, metadata, version, embeddings.get(childCursor++));
                childCount++;
            }
        }
        return new int[]{parentCount, childCount};
    }

    @Override
    public List<VectorizeResultVO> vectorizeAll() {
        List<Document> documents = documentService.list();
        List<VectorizeResultVO> results = new ArrayList<>();
        for (Document document : documents) {
            results.add(vectorize(document.getId()));
        }
        return results;
    }

    private Long insertChunk(Long documentId, Long parentId, boolean parent, ChunkDraft draft, String metadata, String version, DualEmbedding embedding) {
        if (embedding == null) {
            return jdbcTemplate.queryForObject(
                    """
                            INSERT INTO document_chunk
                            ("documentId", "parentId", "isParent", "chunkIndex", content, "sectionNo", "pageNo", metadata, version)
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                            RETURNING id
                            """,
                    Long.class,
                    documentId,
                    parentId,
                    parent ? 1 : 0,
                    draft.getChunkIndex(),
                    draft.getContent(),
                    draft.getSectionNo(),
                    draft.getPageNo(),
                    metadata,
                    version
            );
        }
        return jdbcTemplate.queryForObject(
                """
                        INSERT INTO document_chunk
                        ("documentId", "parentId", "isParent", "chunkIndex", content, "sectionNo", "pageNo", metadata, version, embedding, "sparseEmbedding")
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS vector), CAST(? AS jsonb))
                        RETURNING id
                        """,
                Long.class,
                documentId,
                parentId,
                parent ? 1 : 0,
                draft.getChunkIndex(),
                draft.getContent(),
                draft.getSectionNo(),
                draft.getPageNo(),
                metadata,
                version,
                toDenseLiteral(embedding.getDense()),
                writeJson(embedding.getSparse())
        );
    }

    private void markStatus(long documentId, String status, Integer chunkCount, Timestamp vectorizedAt) {
        jdbcTemplate.update(
                "UPDATE document SET \"vectorStatus\" = ?, \"chunkCount\" = ?, \"vectorizedAt\" = ?, \"updateTime\" = CURRENT_TIMESTAMP WHERE id = ?",
                status,
                chunkCount == null ? 0 : chunkCount,
                vectorizedAt,
                documentId
        );
    }

    private String writeMetadata(ParsedDocumentVO parsed) {
        Map<String, String> metadata = new LinkedHashMap<>();
        if (parsed.getMetadata() != null) {
            metadata.putAll(parsed.getMetadata());
        }
        metadata.put("fileName", parsed.getFileName());
        metadata.put("fileType", parsed.getFileType());
        return writeJson(metadata);
    }

    private String toDenseLiteral(float[] dense) {
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < dense.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(dense[i]);
        }
        builder.append(']');
        return builder.toString();
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "向量元数据保存失败");
        }
    }
}
