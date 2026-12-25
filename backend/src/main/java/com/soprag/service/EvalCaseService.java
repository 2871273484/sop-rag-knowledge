package com.soprag.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.soprag.model.dto.eval.EvalCaseAddRequest;
import com.soprag.model.dto.eval.EvalCaseQueryRequest;
import com.soprag.model.dto.eval.EvalCaseUpdateRequest;
import com.soprag.model.entity.EvalCase;
import com.soprag.model.vo.eval.EvalCaseVO;
import com.soprag.model.vo.eval.EvalSummaryVO;

import java.util.List;

public interface EvalCaseService {

    void ensureReady();

    Page<EvalCaseVO> listByPage(EvalCaseQueryRequest request);

    EvalSummaryVO summary();

    List<EvalCase> listActive();

    long addCase(EvalCaseAddRequest request);

    boolean updateCase(EvalCaseUpdateRequest request);

    boolean deleteCase(long id);

    List<String> parseMustContain(String raw);
}
