package com.soprag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.soprag.common.ErrorCode;
import com.soprag.config.RagProperties;
import com.soprag.embed.BgeM3Client;
import com.soprag.embed.DualEmbedding;
import com.soprag.embed.VectorLiterals;
import com.soprag.exception.BusinessException;
import com.soprag.mapper.FaqMapper;
import com.soprag.model.dto.faq.FaqAddRequest;
import com.soprag.model.dto.faq.FaqQueryRequest;
import com.soprag.model.dto.faq.FaqUpdateRequest;
import com.soprag.model.entity.Faq;
import com.soprag.model.vo.FaqVO;
import com.soprag.rag.FaqHit;
import com.soprag.rag.FaqSeedCatalog;
import com.soprag.service.FaqService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
public class FaqServiceImpl implements FaqService {

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private FaqMapper faqMapper;

    @Resource
    private BgeM3Client bgeM3Client;

    @Resource
    private RagProperties ragProperties;

    @Override
    public void ensureReady() {
        for (FaqSeedCatalog.FaqSeed seed : FaqSeedCatalog.seeds()) {
            jdbcTemplate.update(
                    """
                            INSERT INTO faq (code, question, answer, "documentCode")
                            VALUES (?, ?, ?, ?)
                            ON CONFLICT (code) DO NOTHING
                            """,
                    seed.code(),
                    seed.question(),
                    seed.answer(),
                    seed.documentCode()
            );
            jdbcTemplate.update(
                    """
                            UPDATE faq SET "documentCode" = ?
                            WHERE code = ? AND ("documentCode" IS NULL OR "documentCode" = '')
                            """,
                    seed.documentCode(),
                    seed.code()
            );
        }
        embedPending();
    }

    @Override
    public FaqHit findBest(String question) {
        return findBest(question, null);
    }

    @Override
    public FaqHit findBest(String question, java.util.Set<String> allowedDocumentCodes) {
        ensureReady();
        String normalized = normalize(question);
        if (normalized.isEmpty()) {
            return null;
        }
        if (allowedDocumentCodes != null && allowedDocumentCodes.isEmpty()) {
            return null;
        }
        FaqHit exact = findExact(normalized);
        if (exact != null) {
            return visibleFaq(exact, allowedDocumentCodes);
        }
        if (!bgeM3Client.available()) {
            return null;
        }
        DualEmbedding embedding = bgeM3Client.embed(List.of(question.trim())).getFirst();
        String literal = VectorLiterals.toDenseLiteral(embedding.getDense());
        List<FaqHit> hits = jdbcTemplate.query(
                """
                        SELECT id, code, question, answer, "documentCode",
                               1 - (embedding <=> CAST(? AS vector)) AS score
                        FROM faq
                        WHERE "isDelete" = 0 AND embedding IS NOT NULL
                        ORDER BY embedding <=> CAST(? AS vector)
                        LIMIT 8
                        """,
                (rs, rowNum) -> {
                    FaqHit hit = new FaqHit();
                    hit.setId(rs.getLong("id"));
                    hit.setCode(rs.getString("code"));
                    hit.setQuestion(rs.getString("question"));
                    hit.setAnswer(rs.getString("answer"));
                    hit.setDocumentCode(rs.getString("documentCode"));
                    hit.setScore(rs.getDouble("score"));
                    return hit;
                },
                literal,
                literal
        );
        if (hits.isEmpty()) {
            return null;
        }
        for (FaqHit best : hits) {
            log.info("FAQ 候选: code={}, score={}, question={}", best.getCode(), best.getScore(), best.getQuestion());
            if (best.getScore() < ragProperties.getFaqThreshold()) {
                break;
            }
            FaqHit visible = visibleFaq(best, allowedDocumentCodes);
            if (visible != null) {
                return visible;
            }
        }
        return null;
    }

    @Override
    public Page<FaqVO> listByPage(FaqQueryRequest request) {
        int current = request == null ? 1 : Math.max(request.getCurrent(), 1);
        int pageSize = request == null ? 10 : Math.min(Math.max(request.getPageSize(), 1), 50);
        String keyword = request == null ? null : StringUtils.trimToNull(request.getKeyword());
        LambdaQueryWrapper<Faq> wrapper = new LambdaQueryWrapper<Faq>()
                .and(keyword != null, w -> w.like(Faq::getCode, keyword)
                        .or()
                        .like(Faq::getQuestion, keyword)
                        .or()
                        .like(Faq::getAnswer, keyword))
                .orderByDesc(Faq::getUpdateTime)
                .orderByDesc(Faq::getId);
        Page<Faq> page = faqMapper.selectPage(new Page<>(current, pageSize), wrapper);
        Page<FaqVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(this::toVO).toList());
        return result;
    }

    @Override
    public long addFaq(FaqAddRequest request) {
        if (request == null || StringUtils.isAnyBlank(request.getQuestion(), request.getAnswer())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请填写问题和答案");
        }
        String code = StringUtils.trimToNull(request.getCode());
        if (code == null) {
            code = "FAQ-M-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase(Locale.ROOT);
        }
        if (existsCode(code, null)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "FAQ 编号已存在");
        }
        Date now = new Date();
        Faq faq = new Faq();
        faq.setCode(code);
        faq.setQuestion(request.getQuestion().trim());
        faq.setAnswer(request.getAnswer().trim());
        faq.setDocumentCode(resolveDocumentCode(request.getDocumentCode(), request.getAnswer()));
        faq.setCreateTime(now);
        faq.setUpdateTime(now);
        faq.setIsDelete(0);
        faqMapper.insert(faq);
        embedOne(faq.getId(), faq.getQuestion());
        return faq.getId();
    }

    @Override
    public boolean updateFaq(FaqUpdateRequest request) {
        if (request == null || request.getId() == null || request.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择要修改的 FAQ");
        }
        if (StringUtils.isAnyBlank(request.getQuestion(), request.getAnswer())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请填写问题和答案");
        }
        Faq faq = faqMapper.selectById(request.getId());
        if (faq == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "FAQ 不存在");
        }
        String code = StringUtils.trimToNull(request.getCode());
        if (code == null) {
            code = faq.getCode();
        }
        if (existsCode(code, faq.getId())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "FAQ 编号已存在");
        }
        boolean questionChanged = !faq.getQuestion().equals(request.getQuestion().trim());
        faq.setCode(code);
        faq.setQuestion(request.getQuestion().trim());
        faq.setAnswer(request.getAnswer().trim());
        faq.setDocumentCode(resolveDocumentCode(request.getDocumentCode(), request.getAnswer()));
        faq.setUpdateTime(new Date());
        faqMapper.updateById(faq);
        if (questionChanged) {
            jdbcTemplate.update("UPDATE faq SET embedding = NULL WHERE id = ?", faq.getId());
            embedOne(faq.getId(), faq.getQuestion());
        }
        return true;
    }

    @Override
    public boolean deleteFaq(long id) {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择要删除的 FAQ");
        }
        Faq faq = faqMapper.selectById(id);
        if (faq == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "FAQ 不存在");
        }
        return faqMapper.deleteById(id) > 0;
    }

    private FaqHit findExact(String normalizedQuestion) {
        List<Faq> rows = faqMapper.selectList(new LambdaQueryWrapper<Faq>().orderByAsc(Faq::getId));
        for (Faq row : rows) {
            if (normalizedQuestion.equals(normalize(row.getQuestion()))) {
                FaqHit hit = new FaqHit();
                hit.setId(row.getId());
                hit.setCode(row.getCode());
                hit.setQuestion(row.getQuestion());
                hit.setAnswer(row.getAnswer());
                hit.setDocumentCode(row.getDocumentCode());
                hit.setScore(1.0);
                return hit;
            }
        }
        return null;
    }

    private void embedPending() {
        if (!bgeM3Client.available()) {
            return;
        }
        List<FaqRow> pending = jdbcTemplate.query(
                "SELECT id, question FROM faq WHERE \"isDelete\" = 0 AND embedding IS NULL",
                (rs, rowNum) -> new FaqRow(rs.getLong("id"), rs.getString("question"))
        );
        if (pending.isEmpty()) {
            return;
        }
        List<DualEmbedding> embeddings = bgeM3Client.embed(pending.stream().map(FaqRow::question).toList());
        for (int i = 0; i < pending.size(); i++) {
            jdbcTemplate.update(
                    "UPDATE faq SET embedding = CAST(? AS vector) WHERE id = ?",
                    VectorLiterals.toDenseLiteral(embeddings.get(i).getDense()),
                    pending.get(i).id()
            );
        }
        log.info("FAQ embeddings ready, count={}", pending.size());
    }

    private void embedOne(Long id, String question) {
        if (id == null || !bgeM3Client.available()) {
            return;
        }
        DualEmbedding embedding = bgeM3Client.embed(List.of(question)).getFirst();
        jdbcTemplate.update(
                "UPDATE faq SET embedding = CAST(? AS vector) WHERE id = ?",
                VectorLiterals.toDenseLiteral(embedding.getDense()),
                id
        );
    }

    private boolean existsCode(String code, Long excludeId) {
        LambdaQueryWrapper<Faq> wrapper = new LambdaQueryWrapper<Faq>().eq(Faq::getCode, code);
        if (excludeId != null) {
            wrapper.ne(Faq::getId, excludeId);
        }
        return faqMapper.selectCount(wrapper) > 0;
    }

    private FaqVO toVO(Faq faq) {
        FaqVO vo = new FaqVO();
        vo.setId(faq.getId());
        vo.setCode(faq.getCode());
        vo.setQuestion(faq.getQuestion());
        vo.setAnswer(faq.getAnswer());
        vo.setDocumentCode(faq.getDocumentCode());
        vo.setCreateTime(faq.getCreateTime());
        vo.setUpdateTime(faq.getUpdateTime());
        Boolean embedded = jdbcTemplate.query(
                "SELECT embedding IS NOT NULL FROM faq WHERE id = ?",
                rs -> rs.next() && rs.getBoolean(1),
                faq.getId()
        );
        vo.setEmbedded(Boolean.TRUE.equals(embedded));
        return vo;
    }

    private FaqHit visibleFaq(FaqHit hit, java.util.Set<String> allowedDocumentCodes) {
        if (hit == null) {
            return null;
        }
        if (allowedDocumentCodes == null) {
            return hit;
        }
        String code = hit.getDocumentCode();
        if (code == null || code.isBlank()) {
            return null;
        }
        return allowedDocumentCodes.contains(code.trim().toUpperCase(java.util.Locale.ROOT)) ? hit : null;
    }

    private String resolveDocumentCode(String documentCode, String answer) {
        if (StringUtils.isNotBlank(documentCode)) {
            return documentCode.trim().toUpperCase(Locale.ROOT);
        }
        if (answer == null) {
            return null;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("SOP-[A-Z]{2}-\\d{3}").matcher(answer.toUpperCase(Locale.ROOT));
        return matcher.find() ? matcher.group() : null;
    }

    private String normalize(String text) {
        if (text == null) {
            return "";
        }
        return text.trim()
                .replace("？", "")
                .replace("?", "")
                .replace("。", "")
                .replace(".", "")
                .replace(" ", "")
                .toLowerCase(Locale.ROOT);
    }

    private record FaqRow(long id, String question) {
    }
}
