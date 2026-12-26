package com.soprag.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.soprag.annotation.AuthCheck;
import com.soprag.common.BaseResponse;
import com.soprag.common.DeleteRequest;
import com.soprag.common.ErrorCode;
import com.soprag.common.ResultUtils;
import com.soprag.constant.UserConstant;
import com.soprag.exception.BusinessException;
import com.soprag.model.dto.document.DocumentQueryRequest;
import com.soprag.model.entity.User;
import com.soprag.model.vo.DocumentVO;
import com.soprag.model.vo.VectorizeResultVO;
import com.soprag.model.vo.parse.ParsedDocumentVO;
import com.soprag.service.DocumentService;
import com.soprag.service.DocumentVectorService;
import com.soprag.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/document")
public class DocumentParseController {

    @Resource
    private DocumentService documentService;

    @Resource
    private DocumentVectorService documentVectorService;

    @Resource
    private UserService userService;

    @PostMapping(value = "/parse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<ParsedDocumentVO> parse(@RequestParam("file") MultipartFile file, HttpServletRequest request) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请上传 SOP 文件");
        }
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(documentVectorService.ingest(file, loginUser));
    }

    @GetMapping("/get")
    @AuthCheck
    public BaseResponse<ParsedDocumentVO> getDocument(@RequestParam Long id, HttpServletRequest request) {
        if (id == null || id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文档编号无效");
        }
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(documentService.getParsedDocument(id, loginUser));
    }

    @GetMapping("/list/page")
    @AuthCheck
    public BaseResponse<Page<DocumentVO>> listDocumentByPage(DocumentQueryRequest queryRequest, HttpServletRequest request) {
        User loginUser = userService.getLoginUser(request);
        return ResultUtils.success(documentService.listDocumentByPage(queryRequest, loginUser));
    }

    @PostMapping("/acl")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateAcl(@RequestBody com.soprag.model.dto.document.DocumentAclRequest request) {
        if (request == null || request.getId() == null || request.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文档编号无效");
        }
        documentService.updateAcl(request.getId(), request.getJobRoles());
        return ResultUtils.success(true);
    }

    @PostMapping("/delete")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> deleteDocument(@RequestBody DeleteRequest deleteRequest) {
        if (deleteRequest == null || deleteRequest.getId() == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        return ResultUtils.success(documentService.deleteDocument(deleteRequest.getId()));
    }

    @PostMapping("/vectorize")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<VectorizeResultVO> vectorize(@RequestBody DeleteRequest deleteRequest) {
        if (deleteRequest == null || deleteRequest.getId() == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文档编号无效");
        }
        return ResultUtils.success(documentVectorService.vectorize(deleteRequest.getId()));
    }

    @PostMapping("/vectorize/all")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<VectorizeResultVO>> vectorizeAll() {
        return ResultUtils.success(documentVectorService.vectorizeAll());
    }
}
