package com.soprag.controller;

import com.soprag.annotation.AuthCheck;
import com.soprag.annotation.RateLimit;
import com.soprag.common.BaseResponse;
import com.soprag.common.ErrorCode;
import com.soprag.common.ResultUtils;
import com.soprag.exception.BusinessException;
import com.soprag.model.dto.chat.ChatAskRequest;
import com.soprag.model.entity.User;
import com.soprag.model.vo.chat.ChatAnswerVO;
import com.soprag.model.vo.chat.ChatHistoryVO;
import com.soprag.model.vo.chat.ChatSessionVO;
import com.soprag.service.ChatHistoryService;
import com.soprag.service.RagChatService;
import com.soprag.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/chat")
public class ChatController {

    @Resource
    private RagChatService ragChatService;

    @Resource
    private ChatHistoryService chatHistoryService;

    @Resource
    private UserService userService;

    @PostMapping("/ask")
    @AuthCheck
    @RateLimit(rate = 10, rateInterval = 60)
    public BaseResponse<ChatAnswerVO> ask(@RequestBody ChatAskRequest request, HttpServletRequest httpRequest) {
        if (request == null || StringUtils.isBlank(request.getQuestion())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请输入问题");
        }
        User loginUser = userService.getLoginUser(httpRequest);
        ChatAnswerVO answer = ragChatService.ask(request.getQuestion(), request.getSessionId(), loginUser.getId());
        hideTrace(answer, userService.isAdmin(httpRequest));
        return ResultUtils.success(answer);
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @AuthCheck
    @RateLimit(rate = 10, rateInterval = 60)
    public SseEmitter stream(@RequestBody ChatAskRequest request, HttpServletRequest httpRequest) {
        if (request == null || StringUtils.isBlank(request.getQuestion())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请输入问题");
        }
        User loginUser = userService.getLoginUser(httpRequest);
        return ragChatService.stream(request.getQuestion(), request.getSessionId(), loginUser.getId());
    }

    @GetMapping("/sessions")
    @AuthCheck
    public BaseResponse<List<ChatSessionVO>> sessions(
            @RequestParam(defaultValue = "20") int limit,
            HttpServletRequest httpRequest
    ) {
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(chatHistoryService.listSessions(loginUser.getId(), limit));
    }

    @GetMapping("/history")
    @AuthCheck
    public BaseResponse<ChatHistoryVO> history(
            @RequestParam String sessionId,
            HttpServletRequest httpRequest
    ) {
        if (StringUtils.isBlank(sessionId)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请提供会话编号");
        }
        User loginUser = userService.getLoginUser(httpRequest);
        return ResultUtils.success(chatHistoryService.loadHistory(
                loginUser.getId(),
                sessionId.trim(),
                userService.isAdmin(httpRequest)
        ));
    }

    private void hideTrace(ChatAnswerVO answer, boolean admin) {
        if (answer == null || admin) {
            return;
        }
        answer.setTraceId(null);
        answer.setTraceUrl(null);
    }
}
