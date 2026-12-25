package com.soprag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.common.ErrorCode;
import com.soprag.exception.BusinessException;
import com.soprag.mapper.EvalCaseMapper;
import com.soprag.model.dto.eval.EvalCaseAddRequest;
import com.soprag.model.dto.eval.EvalCaseQueryRequest;
import com.soprag.model.dto.eval.EvalCaseUpdateRequest;
import com.soprag.model.entity.EvalCase;
import com.soprag.model.vo.eval.EvalCaseVO;
import com.soprag.model.vo.eval.EvalSummaryVO;
import com.soprag.rag.EvalSeedCatalog;
import com.soprag.service.EvalCaseService;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class EvalCaseServiceImpl implements EvalCaseService {

    private static final Set<String> CATEGORIES = Set.of(
            EvalSeedCatalog.PROCESS, EvalSeedCatalog.IDENTIFIER, EvalSeedCatalog.COLLOQUIAL);
    private static final Set<String> SOURCES = Set.of(
            EvalSeedCatalog.ENGINEER, EvalSeedCatalog.CONSTRUCTED);

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private EvalCaseMapper evalCaseMapper;

    @Resource
    private ObjectMapper objectMapper;

    @Override
    public void ensureReady() {
        for (EvalSeedCatalog.EvalSeed seed : EvalSeedCatalog.seeds()) {
            jdbcTemplate.update(
                    """
                            INSERT INTO eval_case
                            (code, question, category, source, "documentCode", "sectionNo", "goldSnippet", "mustContain")
                            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                            ON CONFLICT (code) DO NOTHING
                            """,
                    seed.code(),
                    seed.question(),
                    seed.category(),
                    seed.source(),
                    seed.documentCode(),
                    seed.sectionNo(),
                    seed.goldSnippet(),
                    toMustContainJson(seed.mustContain())
            );
        }
    }

    @Override
    public Page<EvalCaseVO> listByPage(EvalCaseQueryRequest request) {
        int current = request == null ? 1 : Math.max(request.getCurrent(), 1);
        int pageSize = request == null ? 10 : Math.min(Math.max(request.getPageSize(), 1), 50);
        String keyword = request == null ? null : StringUtils.trimToNull(request.getKeyword());
        String category = request == null ? null : StringUtils.trimToNull(request.getCategory());
        LambdaQueryWrapper<EvalCase> wrapper = new LambdaQueryWrapper<EvalCase>()
                .eq(category != null, EvalCase::getCategory, category)
                .and(keyword != null, w -> w.like(EvalCase::getCode, keyword)
                        .or()
                        .like(EvalCase::getQuestion, keyword)
                        .or()
                        .like(EvalCase::getDocumentCode, keyword)
                        .or()
                        .like(EvalCase::getGoldSnippet, keyword))
                .orderByAsc(EvalCase::getCode);
        Page<EvalCase> page = evalCaseMapper.selectPage(new Page<>(current, pageSize), wrapper);
        Page<EvalCaseVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(page.getRecords().stream().map(this::toVO).toList());
        return result;
    }

    @Override
    public EvalSummaryVO summary() {
        List<EvalCase> rows = listActive();
        EvalSummaryVO vo = new EvalSummaryVO();
        vo.setTotal(rows.size());
        vo.setProcessCount(rows.stream().filter(item -> EvalSeedCatalog.PROCESS.equals(item.getCategory())).count());
        vo.setIdentifierCount(rows.stream().filter(item -> EvalSeedCatalog.IDENTIFIER.equals(item.getCategory())).count());
        vo.setColloquialCount(rows.stream().filter(item -> EvalSeedCatalog.COLLOQUIAL.equals(item.getCategory())).count());
        vo.setEngineerCount(rows.stream().filter(item -> EvalSeedCatalog.ENGINEER.equals(item.getSource())).count());
        vo.setConstructedCount(rows.stream().filter(item -> EvalSeedCatalog.CONSTRUCTED.equals(item.getSource())).count());
        return vo;
    }

    @Override
    public List<EvalCase> listActive() {
        return evalCaseMapper.selectList(new LambdaQueryWrapper<EvalCase>().orderByAsc(EvalCase::getCode));
    }

    @Override
    public long addCase(EvalCaseAddRequest request) {
        validate(request == null ? null : request.getQuestion(),
                request == null ? null : request.getCategory(),
                request == null ? null : request.getDocumentCode(),
                request == null ? null : request.getGoldSnippet(),
                request == null ? null : request.getMustContain());
        String code = StringUtils.trimToNull(request.getCode());
        if (code == null) {
            code = "EVAL-M-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
        }
        if (existsCode(code, null)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "评测题编号已存在");
        }
        Date now = new Date();
        EvalCase entity = new EvalCase();
        fill(entity, request.getQuestion(), request.getCategory(), request.getSource(),
                request.getDocumentCode(), request.getSectionNo(), request.getGoldSnippet(), request.getMustContain());
        entity.setCode(code);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        entity.setIsDelete(0);
        evalCaseMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public boolean updateCase(EvalCaseUpdateRequest request) {
        if (request == null || request.getId() == null || request.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择要修改的评测题");
        }
        validate(request.getQuestion(), request.getCategory(), request.getDocumentCode(),
                request.getGoldSnippet(), request.getMustContain());
        EvalCase entity = evalCaseMapper.selectById(request.getId());
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "评测题不存在");
        }
        String code = StringUtils.trimToNull(request.getCode());
        if (code == null) {
            code = entity.getCode();
        }
        if (existsCode(code, entity.getId())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "评测题编号已存在");
        }
        entity.setCode(code);
        fill(entity, request.getQuestion(), request.getCategory(), request.getSource(),
                request.getDocumentCode(), request.getSectionNo(), request.getGoldSnippet(), request.getMustContain());
        entity.setUpdateTime(new Date());
        return evalCaseMapper.updateById(entity) > 0;
    }

    @Override
    public boolean deleteCase(long id) {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择要删除的评测题");
        }
        EvalCase entity = evalCaseMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "评测题不存在");
        }
        return evalCaseMapper.deleteById(id) > 0;
    }

    @Override
    public List<String> parseMustContain(String raw) {
        if (StringUtils.isBlank(raw)) {
            return List.of();
        }
        String text = raw.trim();
        if (text.startsWith("[")) {
            try {
                return objectMapper.readValue(text, new TypeReference<List<String>>() {
                }).stream().map(String::trim).filter(StringUtils::isNotBlank).toList();
            } catch (Exception ignored) {
                // fall through to comma split
            }
        }
        return List.of(text.split("[,，]")).stream().map(String::trim).filter(StringUtils::isNotBlank).toList();
    }

    private void fill(EvalCase entity, String question, String category, String source,
                      String documentCode, String sectionNo, String goldSnippet, String mustContain) {
        entity.setQuestion(question.trim());
        entity.setCategory(normalizeCategory(category));
        entity.setSource(normalizeSource(source));
        entity.setDocumentCode(documentCode.trim());
        entity.setSectionNo(StringUtils.trimToNull(sectionNo));
        entity.setGoldSnippet(goldSnippet.trim());
        entity.setMustContain(toMustContainJson(mustContain));
    }

    private void validate(String question, String category, String documentCode, String goldSnippet, String mustContain) {
        if (StringUtils.isAnyBlank(question, category, documentCode, goldSnippet, mustContain)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请填写问题、分类、目标 SOP、标准片段和命中关键词");
        }
        if (!CATEGORIES.contains(normalizeCategory(category))) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "分类只能是流程咨询、精确标识或口语表述");
        }
    }

    private String normalizeCategory(String category) {
        String value = StringUtils.trimToEmpty(category).toLowerCase(Locale.ROOT);
        return switch (value) {
            case "流程咨询", "process" -> EvalSeedCatalog.PROCESS;
            case "精确标识", "identifier" -> EvalSeedCatalog.IDENTIFIER;
            case "口语表述", "colloquial" -> EvalSeedCatalog.COLLOQUIAL;
            default -> value;
        };
    }

    private String normalizeSource(String source) {
        String value = StringUtils.trimToEmpty(source).toLowerCase(Locale.ROOT);
        if (value.isEmpty() || "构造".equals(source) || EvalSeedCatalog.CONSTRUCTED.equals(value)) {
            return EvalSeedCatalog.CONSTRUCTED;
        }
        if ("工程师".equals(source) || "日常".equals(source) || EvalSeedCatalog.ENGINEER.equals(value)) {
            return EvalSeedCatalog.ENGINEER;
        }
        if (!SOURCES.contains(value)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "来源只能是工程师日常或场景构造");
        }
        return value;
    }

    private boolean existsCode(String code, Long excludeId) {
        LambdaQueryWrapper<EvalCase> wrapper = new LambdaQueryWrapper<EvalCase>().eq(EvalCase::getCode, code);
        if (excludeId != null) {
            wrapper.ne(EvalCase::getId, excludeId);
        }
        return evalCaseMapper.selectCount(wrapper) > 0;
    }

    private String toMustContainJson(String raw) {
        try {
            return objectMapper.writeValueAsString(parseMustContain(raw));
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "命中关键词格式不对");
        }
    }

    private EvalCaseVO toVO(EvalCase entity) {
        EvalCaseVO vo = new EvalCaseVO();
        BeanUtils.copyProperties(entity, vo);
        vo.setMustContain(String.join("，", parseMustContain(entity.getMustContain())));
        return vo;
    }
}
