package com.soprag.exception;

import com.soprag.common.BaseResponse;
import com.soprag.common.ErrorCode;
import com.soprag.common.ResultUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

import java.io.IOException;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public BaseResponse<?> businessExceptionHandler(
            BusinessException e,
            HttpServletRequest request,
            HttpServletResponse response
    ) throws IOException {
        log.error("BusinessException", e);
        if (isChatStream(request)) {
            writeSseError(response, e.getMessage());
            return null;
        }
        return ResultUtils.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public BaseResponse<?> maxUploadSizeExceededExceptionHandler(MaxUploadSizeExceededException e) {
        log.error("MaxUploadSizeExceededException", e);
        return ResultUtils.error(ErrorCode.PARAMS_ERROR, "文件过大，单份 SOP 请控制在 30MB 以内");
    }

    @ExceptionHandler(MultipartException.class)
    public BaseResponse<?> multipartExceptionHandler(MultipartException e) {
        log.error("MultipartException", e);
        return ResultUtils.error(ErrorCode.PARAMS_ERROR, "文件上传失败");
    }

    @ExceptionHandler(RuntimeException.class)
    public BaseResponse<?> runtimeExceptionHandler(RuntimeException e) {
        log.error("RuntimeException", e);
        return ResultUtils.error(ErrorCode.SYSTEM_ERROR, "系统错误");
    }

    private boolean isChatStream(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri != null && uri.endsWith("/chat/stream");
    }

    private void writeSseError(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
        response.setCharacterEncoding("UTF-8");
        String text = message == null ? "问答失败" : message.replace("\r", " ").replace("\n", " ");
        response.getWriter().write("event: business-error\ndata: " + text + "\n\n");
        response.getWriter().flush();
    }
}
