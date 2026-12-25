package com.soprag.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.soprag.annotation.AuthCheck;
import com.soprag.common.BaseResponse;
import com.soprag.common.DeleteRequest;
import com.soprag.common.ErrorCode;
import com.soprag.common.ResultUtils;
import com.soprag.constant.UserConstant;
import com.soprag.exception.BusinessException;
import com.soprag.model.dto.eval.EvalCaseAddRequest;
import com.soprag.model.dto.eval.EvalCaseQueryRequest;
import com.soprag.model.dto.eval.EvalCaseUpdateRequest;
import com.soprag.model.vo.eval.EvalCaseVO;
import com.soprag.model.vo.eval.EvalRunVO;
import com.soprag.model.vo.eval.EvalSummaryVO;
import com.soprag.service.EvalCaseService;
import com.soprag.service.EvalRunService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/eval")
public class EvalController {

    @Resource
    private EvalCaseService evalCaseService;

    @Resource
    private EvalRunService evalRunService;

    @GetMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<EvalCaseVO>> listByPage(EvalCaseQueryRequest request) {
        evalCaseService.ensureReady();
        return ResultUtils.success(evalCaseService.listByPage(request));
    }

    @GetMapping("/summary")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<EvalSummaryVO> summary() {
        evalCaseService.ensureReady();
        return ResultUtils.success(evalCaseService.summary());
    }

    @PostMapping("/add")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Long> add(@RequestBody EvalCaseAddRequest request) {
        return ResultUtils.success(evalCaseService.addCase(request));
    }

    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> update(@RequestBody EvalCaseUpdateRequest request) {
        return ResultUtils.success(evalCaseService.updateCase(request));
    }

    @PostMapping("/delete")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> delete(@RequestBody DeleteRequest request) {
        if (request == null || request.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择要删除的评测题");
        }
        return ResultUtils.success(evalCaseService.deleteCase(request.getId()));
    }

    @PostMapping("/run")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<EvalRunVO> run() {
        return ResultUtils.success(evalRunService.startRun());
    }

    @GetMapping("/run/latest")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<EvalRunVO> latest() {
        return ResultUtils.success(evalRunService.latest());
    }
}
