package com.soprag.controller;

import com.soprag.annotation.AuthCheck;
import com.soprag.common.BaseResponse;
import com.soprag.common.ErrorCode;
import com.soprag.common.ResultUtils;
import com.soprag.exception.BusinessException;
import com.soprag.model.dto.retrieve.RetrieveRequest;
import com.soprag.model.vo.retrieve.RetrieveResultVO;
import com.soprag.service.HybridRetrieveService;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/retrieve")
public class RetrieveController {

    @Resource
    private HybridRetrieveService hybridRetrieveService;

    @PostMapping
    @AuthCheck
    public BaseResponse<RetrieveResultVO> retrieve(@RequestBody RetrieveRequest request) {
        if (request == null || StringUtils.isBlank(request.getQuery())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请输入检索问题");
        }
        return ResultUtils.success(hybridRetrieveService.retrieve(request.getQuery()));
    }
}
