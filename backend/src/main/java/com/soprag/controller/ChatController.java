package com.soprag.controller;

import com.soprag.annotation.AuthCheck;
import com.soprag.common.BaseResponse;
import com.soprag.common.ErrorCode;
import com.soprag.common.ResultUtils;
import com.soprag.exception.BusinessException;
import com.soprag.model.dto.chat.ChatAskRequest;
import com.soprag.model.vo.chat.ChatAnswerVO;
import com.soprag.service.RagChatService;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/chat")
public class ChatController {

    @Resource
    private RagChatService ragChatService;

    @PostMapping("/ask")
    @AuthCheck
    public BaseResponse<ChatAnswerVO> ask(@RequestBody ChatAskRequest request) {
        if (request == null || StringUtils.isBlank(request.getQuestion())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请输入问题");
        }
        return ResultUtils.success(ragChatService.ask(request.getQuestion(), request.getSessionId()));
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @AuthCheck
    public SseEmitter stream(@RequestBody ChatAskRequest request) {
        if (request == null || StringUtils.isBlank(request.getQuestion())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请输入问题");
        }
        return ragChatService.stream(request.getQuestion(), request.getSessionId());
    }
}
