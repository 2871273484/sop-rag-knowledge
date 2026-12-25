package com.soprag.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.soprag.annotation.AuthCheck;
import com.soprag.common.BaseResponse;
import com.soprag.common.DeleteRequest;
import com.soprag.common.ErrorCode;
import com.soprag.common.ResultUtils;
import com.soprag.constant.UserConstant;
import com.soprag.exception.BusinessException;
import com.soprag.model.dto.faq.FaqAddRequest;
import com.soprag.model.dto.faq.FaqQueryRequest;
import com.soprag.model.dto.faq.FaqUpdateRequest;
import com.soprag.model.vo.FaqVO;
import com.soprag.service.FaqService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/faq")
public class FaqController {

    @Resource
    private FaqService faqService;

    @GetMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<FaqVO>> listByPage(FaqQueryRequest request) {
        return ResultUtils.success(faqService.listByPage(request));
    }

    @PostMapping("/add")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Long> add(@RequestBody FaqAddRequest request) {
        return ResultUtils.success(faqService.addFaq(request));
    }

    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> update(@RequestBody FaqUpdateRequest request) {
        return ResultUtils.success(faqService.updateFaq(request));
    }

    @PostMapping("/delete")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> delete(@RequestBody DeleteRequest request) {
        if (request == null || request.getId() == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请选择要删除的 FAQ");
        }
        return ResultUtils.success(faqService.deleteFaq(request.getId()));
    }
}
