package com.soprag.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.soprag.common.ErrorCode;
import com.soprag.config.RetrieveProperties;
import com.soprag.exception.BusinessException;
import com.soprag.mapper.EvalRunMapper;
import com.soprag.model.entity.EvalCase;
import com.soprag.model.entity.EvalRun;
import com.soprag.model.vo.eval.EvalHitVO;
import com.soprag.model.vo.eval.EvalItemResultVO;
import com.soprag.model.vo.eval.EvalRunVO;
import com.soprag.model.vo.retrieve.RetrieveHitVO;
import com.soprag.model.vo.retrieve.RetrieveResultVO;
import com.soprag.rag.EvalHitMatcher;
import com.soprag.rag.EvalSeedCatalog;
import com.soprag.service.EvalCaseService;
import com.soprag.service.EvalRunService;
import com.soprag.service.HybridRetrieveService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
public class EvalRunServiceImpl implements EvalRunService {

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean running = new AtomicBoolean(false);

    @Resource
    private EvalRunMapper evalRunMapper;

    @Resource
    private EvalCaseService evalCaseService;

    @Resource
    private HybridRetrieveService hybridRetrieveService;

    @Resource
    private RetrieveProperties retrieveProperties;

    @Resource
    private ObjectMapper objectMapper;


    @Override
    public EvalRunVO startRun() {
        evalCaseService.ensureReady();
        List<EvalCase> cases = evalCaseService.listActive();
        if (cases.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "评测集是空的，请先录入题目");
        }
        if (!running.compareAndSet(false, true)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "已有一轮评测在跑，请等它结束");
        }
        EvalRun run = new EvalRun();
        run.setStatus("running");
        run.setTotal(cases.size());
        run.setFinished(0);
        run.setHitCount(0);
        run.setCreateTime(new Date());
        run.setMessage("正在按 Top5 核对标准片段");
        evalRunMapper.insert(run);
        Long runId = run.getId();
        executor.execute(() -> execute(runId, cases));
        return toVO(evalRunMapper.selectById(runId), false);
    }

    @Override
    public EvalRunVO latest() {
        EvalRun run = evalRunMapper.selectOne(new LambdaQueryWrapper<EvalRun>()
                .orderByDesc(EvalRun::getId)
                .last("LIMIT 1"));
        if (run == null) {
            return null;
        }
        return toVO(run, true);
    }

    private void execute(Long runId, List<EvalCase> cases) {
        int k = Math.max(retrieveProperties.getFinalTopK(), 1);
        List<EvalItemResultVO> items = new ArrayList<>();
        int hitCount = 0;
        int denseHit = 0;
        int sparseHit = 0;
        int processTotal = 0;
        int processHit = 0;
        int identifierTotal = 0;
        int identifierHit = 0;
        int colloquialTotal = 0;
        int colloquialHit = 0;
        int denseIdentifierHit = 0;
        try {
            for (int i = 0; i < cases.size(); i++) {
                EvalCase evalCase = cases.get(i);
                EvalItemResultVO item = evaluateOne(evalCase, k);
                items.add(item);
                if (item.isHit()) {
                    hitCount++;
                }
                if (item.isDenseHit()) {
                    denseHit++;
                }
                if (item.isSparseHit()) {
                    sparseHit++;
                }
                if (EvalSeedCatalog.PROCESS.equals(evalCase.getCategory())) {
                    processTotal++;
                    if (item.isHit()) {
                        processHit++;
                    }
                } else if (EvalSeedCatalog.IDENTIFIER.equals(evalCase.getCategory())) {
                    identifierTotal++;
                    if (item.isHit()) {
                        identifierHit++;
                    }
                    if (item.isDenseHit()) {
                        denseIdentifierHit++;
                    }
                } else if (EvalSeedCatalog.COLLOQUIAL.equals(evalCase.getCategory())) {
                    colloquialTotal++;
                    if (item.isHit()) {
                        colloquialHit++;
                    }
                }
                EvalRun progress = evalRunMapper.selectById(runId);
                if (progress != null) {
                    progress.setFinished(i + 1);
                    progress.setHitCount(hitCount);
                    progress.setMessage("已评 " + (i + 1) + " / " + cases.size());
                    evalRunMapper.updateById(progress);
                }
            }
            EvalRun done = evalRunMapper.selectById(runId);
            if (done == null) {
                return;
            }
            done.setStatus("done");
            done.setFinished(cases.size());
            done.setHitCount(hitCount);
            done.setRecallAt5(ratio(hitCount, cases.size()));
            done.setDenseRecallAt5(ratio(denseHit, cases.size()));
            done.setSparseRecallAt5(ratio(sparseHit, cases.size()));
            done.setProcessRecall(ratio(processHit, processTotal));
            done.setIdentifierRecall(ratio(identifierHit, identifierTotal));
            done.setColloquialRecall(ratio(colloquialHit, colloquialTotal));
            done.setDenseIdentifierRecall(ratio(denseIdentifierHit, identifierTotal));
            done.setReportJson(objectMapper.writeValueAsString(items));
            done.setMessage("评测完成。recall@5 看正确片段有没有进 Top5。");
            done.setFinishTime(new Date());
            evalRunMapper.updateById(done);
        } catch (Exception e) {
            log.warn("评测失败: {}", e.getMessage());
            EvalRun failed = evalRunMapper.selectById(runId);
            if (failed != null) {
                failed.setStatus("failed");
                failed.setMessage(e.getMessage() == null ? "评测失败" : e.getMessage());
                failed.setFinishTime(new Date());
                evalRunMapper.updateById(failed);
            }
        } finally {
            running.set(false);
        }
    }

    private EvalItemResultVO evaluateOne(EvalCase evalCase, int k) {
        RetrieveResultVO result = hybridRetrieveService.retrieve(evalCase.getQuestion());
        List<String> mustContain = evalCaseService.parseMustContain(evalCase.getMustContain());
        EvalItemResultVO item = new EvalItemResultVO();
        item.setCaseId(evalCase.getId());
        item.setCode(evalCase.getCode());
        item.setQuestion(evalCase.getQuestion());
        item.setCategory(evalCase.getCategory());
        item.setDocumentCode(evalCase.getDocumentCode());
        item.setGoldSnippet(evalCase.getGoldSnippet());
        item.setHit(EvalHitMatcher.hit(evalCase.getDocumentCode(), mustContain, result.getHits(), k));
        item.setDenseHit(EvalHitMatcher.hit(evalCase.getDocumentCode(), mustContain, result.getDenseHits(), k));
        item.setSparseHit(EvalHitMatcher.hit(evalCase.getDocumentCode(), mustContain, result.getSparseHits(), k));
        item.setTopHits(toTopHits(result.getHits(), k));
        return item;
    }

    private List<EvalHitVO> toTopHits(List<RetrieveHitVO> hits, int k) {
        List<EvalHitVO> list = new ArrayList<>();
        if (hits == null) {
            return list;
        }
        int limit = Math.min(k, hits.size());
        for (int i = 0; i < limit; i++) {
            RetrieveHitVO hit = hits.get(i);
            EvalHitVO vo = new EvalHitVO();
            vo.setRank(i + 1);
            vo.setDocumentCode(hit.getDocumentCode());
            vo.setSectionNo(hit.getSectionNo());
            String content = hit.getContent() == null ? "" : hit.getContent().replaceAll("\\s+", " ").trim();
            vo.setContent(content.length() > 160 ? content.substring(0, 160) + "…" : content);
            list.add(vo);
        }
        return list;
    }

    private EvalRunVO toVO(EvalRun run, boolean withItems) {
        EvalRunVO vo = new EvalRunVO();
        BeanUtils.copyProperties(run, vo);
        if (withItems && StringUtils.isNotBlank(run.getReportJson())) {
            try {
                vo.setItems(objectMapper.readValue(run.getReportJson(), new TypeReference<List<EvalItemResultVO>>() {
                }));
            } catch (Exception e) {
                vo.setItems(List.of());
            }
        }
        return vo;
    }

    private Double ratio(int hit, int total) {
        if (total <= 0) {
            return 0D;
        }
        return Math.round(hit * 10000.0 / total) / 10000.0;
    }
}
