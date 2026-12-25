package com.soprag.aop;

import com.baomidou.mybatisplus.core.toolkit.CollectionUtils;
import com.soprag.annotation.AuthCheck;
import com.soprag.common.ErrorCode;
import com.soprag.constant.UserConstant;
import com.soprag.exception.BusinessException;
import com.soprag.model.entity.User;
import com.soprag.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Aspect
@Component
@Order(1)
public class AuthInterceptor {

    @Resource
    private UserService userService;

    @Around("@annotation(authCheck)")
    public Object doInterceptor(ProceedingJoinPoint joinPoint, AuthCheck authCheck) throws Throwable {
        List<String> anyRole = Arrays.stream(authCheck.anyRole()).filter(StringUtils::isNotBlank).collect(Collectors.toList());
        String mustRole = authCheck.mustRole();
        RequestAttributes requestAttributes = RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = ((ServletRequestAttributes) requestAttributes).getRequest();
        User user = userService.getLoginUser(request);
        if (CollectionUtils.isNotEmpty(anyRole)) {
            String userRole = user.getUserRole();
            boolean matched = anyRole.stream().anyMatch(role -> roleMatches(userRole, role));
            if (!matched) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
            }
        }
        if (StringUtils.isNotBlank(mustRole)) {
            String userRole = user.getUserRole();
            if (!roleMatches(userRole, mustRole)) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
            }
        }
        return joinPoint.proceed();
    }

    private boolean roleMatches(String actual, String required) {
        if (required.equals(actual)) {
            return true;
        }
        if (UserConstant.ADMIN_ROLE.equals(required)) {
            return "1".equals(actual);
        }
        if (UserConstant.DEFAULT_ROLE.equals(required)) {
            return "0".equals(actual);
        }
        return false;
    }
}
