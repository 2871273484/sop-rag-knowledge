package com.soprag.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.common.ErrorCode;
import com.soprag.config.RetrieveProperties;
import com.soprag.embed.BgeM3Client;
import com.soprag.embed.DualEmbedding;
import com.soprag.embed.VectorLiterals;
import com.soprag.exception.BusinessException;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import com.soprag.model.vo.retrieve.RetrieveResultVO;
import com.soprag.retrieve.ChunkHit;
import com.soprag.rag.RagTraceService;
import com.soprag.service.HybridRetrieveService;
import jakarta.annotation.Resource;
import org.springframework.beans.BeanUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class HybridRetrieveServiceImpl implements HybridRetrieveService {

    private static final String CHILD_SELECT = """
            SELECT c.id, c."documentId", c."parentId", c.content, c."sectionNo", c."pageNo",
                   CAST(c."sparseEmbedding" AS text) AS sparse,
                   d."documentCode", d.title, d.version, d."fileName"
            FROM document_chunk c
            JOIN document d ON d.id = c."documentId"
            WHERE c."isDelete" = 0
              AND c."isParent" = 0
              AND d."isDelete" = 0
              AND d."vectorStatus" = 'ready'
            """;

    @Resource
    private BgeM3Client bgeM3Client;

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private RetrieveProperties retrieveProperties;

    @Resource
    private RagTraceService ragTraceService;

    @Override
    public RetrieveResultVO retrieve(String query) {
        return retrieve(query, null);
    }

    @Override
    public RetrieveResultVO retrieve(String query, List<Long> documentIds) {
        String normalized = query == null ? "" : query.trim();
        if (normalized.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请输入检索问题");
        }
        if (!bgeM3Client.available()) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "BGE-M3 服务未启动，请先运行本地 8081 编码服务");
        }

        RetrieveResultVO result = new RetrieveResultVO();
        result.setQuery(normalized);
        if (documentIds != null && documentIds.isEmpty()) {
            result.setDenseHits(List.of());
            result.setSparseHits(List.of());
            result.setRrfHits(List.of());
            result.setHits(List.of());
            result.setRerankUsed(false);
            return result;
        }

        DualEmbedding embedding = ragTraceService.observe("embedding", "embedding", normalized, () -> {
            long embedStart = System.currentTimeMillis();
            DualEmbedding encoded = bgeM3Client.embed(List.of(normalized)).getFirst();
            result.setEmbedMs(System.currentTimeMillis() - embedStart);
            return encoded;
        });

        List<ChunkHit> denseHits = ragTraceService.observe("dense", "retriever", normalized, () -> {
            long denseStart = System.currentTimeMillis();
            List<ChunkHit> hits = searchDense(embedding, documentIds);
            result.setDenseMs(System.currentTimeMillis() - denseStart);
            result.setDenseHits(toVoList(hits));
            return hits;
        });

        List<ChunkHit> sparseHits = ragTraceService.observe("sparse", "retriever", normalized, () -> {
            long sparseStart = System.currentTimeMillis();
            List<ChunkHit> hits = searchSparse(embedding, documentIds);
            result.setSparseMs(System.currentTimeMillis() - sparseStart);
            result.setSparseHits(toVoList(hits));
            return hits;
        });

        List<ChunkHit> fused = ragTraceService.observe("rrf", "span",
                Map.of("dense", denseHits.size(), "sparse", sparseHits.size()),
                () -> {
                    long rrfStart = System.currentTimeMillis();
                    List<ChunkHit> fusedHits = rrfFuse(denseHits, sparseHits);
                    result.setRrfMs(System.currentTimeMillis() - rrfStart);
                    result.setRrfHits(toVoList(fusedHits));
                    return fusedHits;
                });

        List<ChunkHit> candidates = fused.stream()
                .limit(Math.max(retrieveProperties.getRerankCandidates(), retrieveProperties.getFinalTopK()))
                .collect(Collectors.toCollection(ArrayList::new));

        List<ChunkHit> ranked = ragTraceService.observe("rerank", "span",
                Map.of("query", normalized, "candidates", candidates.size()),
                () -> {
                    long rerankStart = System.currentTimeMillis();
                    List<ChunkHit> rankedHits = rerank(normalized, candidates, result);
                    result.setRerankMs(System.currentTimeMillis() - rerankStart);
                    return rankedHits;
                });

        List<ChunkHit> top = ranked.stream()
                .limit(retrieveProperties.getFinalTopK())
                .collect(Collectors.toCollection(ArrayList::new));
        attachParents(top);
        result.setHits(toVoList(top));
        return result;
    }

    private List<ChunkHit> searchDense(DualEmbedding embedding, List<Long> documentIds) {
        String literal = VectorLiterals.toDenseLiteral(embedding.getDense());
        int topK = Math.max(retrieveProperties.getDenseTopK(), 1);
        double minScore = retrieveProperties.getDenseMinScore();
        String sql = """
                SELECT c.id, c."documentId", c."parentId", c.content, c."sectionNo", c."pageNo",
                       d."documentCode", d.title, d.version, d."fileName",
                       1 - (c.embedding <=> CAST(? AS vector)) AS score
                FROM document_chunk c
                JOIN document d ON d.id = c."documentId"
                WHERE c."isDelete" = 0
                  AND c."isParent" = 0
                  AND c.embedding IS NOT NULL
                  AND d."isDelete" = 0
                  AND d."vectorStatus" = 'ready'
                  AND 1 - (c.embedding <=> CAST(? AS vector)) >= ?
                """ + documentFilter(documentIds) + """
                ORDER BY c.embedding <=> CAST(? AS vector)
                LIMIT ?
                """;
        List<ChunkHit> hits = jdbcTemplate.query(sql, (rs, rowNum) -> {
            ChunkHit hit = mapBase(rs.getLong("id"), rs.getLong("documentId"), rs.getObject("parentId"),
                    rs.getString("content"), rs.getString("sectionNo"), rs.getObject("pageNo"),
                    rs.getString("documentCode"), rs.getString("title"), rs.getString("version"),
                    rs.getString("fileName"));
            hit.setDenseScore(rs.getDouble("score"));
            hit.getSources().add("dense");
            return hit;
        }, literal, literal, minScore, literal, topK);
        for (int i = 0; i < hits.size(); i++) {
            hits.get(i).setDenseRank(i + 1);
        }
        return hits;
    }

    private List<ChunkHit> searchSparse(DualEmbedding embedding, List<Long> documentIds) {
        Map<String, Float> querySparse = embedding.getSparse();
        if (querySparse == null || querySparse.isEmpty()) {
            return List.of();
        }
        List<ChunkHit> scored = new ArrayList<>();
        jdbcTemplate.query(CHILD_SELECT + documentFilter(documentIds) + " AND c.\"sparseEmbedding\" IS NOT NULL", rs -> {
            Map<String, Float> docSparse = readSparse(rs.getString("sparse"));
            double score = sparseDot(querySparse, docSparse);
            if (score <= 0) {
                return;
            }
            ChunkHit hit = mapBase(rs.getLong("id"), rs.getLong("documentId"), rs.getObject("parentId"),
                    rs.getString("content"), rs.getString("sectionNo"), rs.getObject("pageNo"),
                    rs.getString("documentCode"), rs.getString("title"), rs.getString("version"),
                    rs.getString("fileName"));
            hit.setSparseScore(score);
            hit.getSources().add("sparse");
            scored.add(hit);
        });
        scored.sort(Comparator.comparing(ChunkHit::getSparseScore, Comparator.nullsLast(Comparator.reverseOrder())));
        int topK = Math.max(retrieveProperties.getSparseTopK(), 1);
        List<ChunkHit> hits = scored.size() > topK ? new ArrayList<>(scored.subList(0, topK)) : scored;
        for (int i = 0; i < hits.size(); i++) {
            hits.get(i).setSparseRank(i + 1);
        }
        return hits;
    }

    private List<ChunkHit> rrfFuse(List<ChunkHit> denseHits, List<ChunkHit> sparseHits) {
        int k = Math.max(retrieveProperties.getRrfK(), 1);
        Map<Long, ChunkHit> byId = new LinkedHashMap<>();
        for (ChunkHit dense : denseHits) {
            ChunkHit copy = copyHit(dense);
            double rrf = 1.0 / (k + dense.getDenseRank());
            copy.setRrfScore(rrf);
            byId.put(copy.getChunkId(), copy);
        }
        for (ChunkHit sparse : sparseHits) {
            ChunkHit existing = byId.get(sparse.getChunkId());
            double add = 1.0 / (k + sparse.getSparseRank());
            if (existing == null) {
                ChunkHit copy = copyHit(sparse);
                copy.setRrfScore(add);
                byId.put(copy.getChunkId(), copy);
            } else {
                existing.setSparseRank(sparse.getSparseRank());
                existing.setSparseScore(sparse.getSparseScore());
                if (!existing.getSources().contains("sparse")) {
                    existing.getSources().add("sparse");
                }
                existing.setRrfScore((existing.getRrfScore() == null ? 0 : existing.getRrfScore()) + add);
            }
        }
        return byId.values().stream()
                .sorted(Comparator.comparing(ChunkHit::getRrfScore, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    private List<ChunkHit> rerank(String query, List<ChunkHit> candidates, RetrieveResultVO result) {
        if (candidates.isEmpty()) {
            result.setRerankUsed(false);
            return candidates;
        }
        try {
            List<String> passages = candidates.stream().map(ChunkHit::getContent).toList();
            List<Double> scores = bgeM3Client.rerank(query, passages, retrieveProperties.getRerankTimeoutSeconds());
            for (int i = 0; i < candidates.size(); i++) {
                candidates.get(i).setRerankScore(scores.get(i));
            }
            candidates.sort(Comparator.comparing(ChunkHit::getRerankScore, Comparator.nullsLast(Comparator.reverseOrder())));
            result.setRerankUsed(true);
            return candidates;
        } catch (Exception e) {
            result.setRerankUsed(false);
            return candidates;
        }
    }

    private void attachParents(List<ChunkHit> hits) {
        List<Long> parentIds = hits.stream()
                .map(ChunkHit::getParentId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (parentIds.isEmpty()) {
            return;
        }
        String in = parentIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        Map<Long, String> parents = new HashMap<>();
        jdbcTemplate.query("SELECT id, content FROM document_chunk WHERE id IN (" + in + ") AND \"isDelete\" = 0", rs -> {
            parents.put(rs.getLong("id"), rs.getString("content"));
        });
        for (ChunkHit hit : hits) {
            if (hit.getParentId() != null) {
                hit.setParentContent(parents.get(hit.getParentId()));
            }
        }
    }

    private ChunkHit mapBase(long id, long documentId, Object parentId, String content, String sectionNo, Object pageNo,
                             String documentCode, String title, String version, String fileName) {
        ChunkHit hit = new ChunkHit();
        hit.setChunkId(id);
        hit.setDocumentId(documentId);
        if (parentId instanceof Number number) {
            hit.setParentId(number.longValue());
        }
        hit.setContent(content);
        hit.setSectionNo(sectionNo);
        if (pageNo instanceof Number number) {
            hit.setPageNo(number.intValue());
        }
        hit.setDocumentCode(documentCode);
        hit.setDocumentTitle(title);
        hit.setVersion(version);
        hit.setFileName(fileName);
        return hit;
    }

    private Map<String, Float> readSparse(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Float>>() {
            });
        } catch (Exception e) {
            return Map.of();
        }
    }

    private double sparseDot(Map<String, Float> query, Map<String, Float> doc) {
        double score = 0;
        for (Map.Entry<String, Float> entry : query.entrySet()) {
            Float weight = doc.get(entry.getKey());
            if (weight != null) {
                score += entry.getValue() * weight;
            }
        }
        return score;
    }

    private String documentFilter(List<Long> documentIds) {
        if (documentIds == null) {
            return "";
        }
        String in = documentIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        return " AND d.id IN (" + in + ") ";
    }

    private ChunkHit copyHit(ChunkHit source) {
        ChunkHit copy = new ChunkHit();
        BeanUtils.copyProperties(source, copy);
        copy.setSources(new ArrayList<>(source.getSources()));
        return copy;
    }

    private List<RetrieveHitVO> toVoList(List<ChunkHit> hits) {
        List<RetrieveHitVO> list = new ArrayList<>();
        for (ChunkHit hit : hits) {
            RetrieveHitVO vo = new RetrieveHitVO();
            BeanUtils.copyProperties(hit, vo);
            vo.setSources(new ArrayList<>(hit.getSources()));
            list.add(vo);
        }
        return list;
    }
}
