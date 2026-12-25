package com.soprag.controller;

import com.soprag.annotation.AuthCheck;
import com.soprag.common.BaseResponse;
import com.soprag.common.ErrorCode;
import com.soprag.common.ResultUtils;
import com.soprag.constant.UserConstant;
import com.soprag.exception.BusinessException;
import com.soprag.model.entity.DocumentUpdateLog;
import com.soprag.model.entity.User;
import com.soprag.model.vo.DocumentInboxFileVO;
import com.soprag.model.vo.DocumentUpdateItemVO;
import com.soprag.model.vo.DocumentUpdateScanVO;
import com.soprag.service.DocumentUpdateService;
import com.soprag.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/document-update")
public class DocumentUpdateController {

    @Resource
    private DocumentUpdateService documentUpdateService;

    @Resource
    private UserService userService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<DocumentUpdateItemVO> upload(@RequestParam("file") MultipartFile file, HttpServletRequest request) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请上传 SOP 文件");
        }
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(documentUpdateService.uploadAndApply(file, loginUser));
    }

    @PostMapping("/scan")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<DocumentUpdateScanVO> scan(HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(documentUpdateService.scanInbox(loginUser));
    }

    @GetMapping("/inbox")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<DocumentInboxFileVO>> inbox() {
        return ResultUtils.success(documentUpdateService.listInbox());
    }

    @GetMapping("/logs")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<DocumentUpdateLog>> logs(@RequestParam(defaultValue = "20") int limit) {
        return ResultUtils.success(documentUpdateService.listRecentLogs(limit));
    }
}
