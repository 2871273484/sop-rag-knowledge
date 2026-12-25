package com.soprag.aop;

import com.soprag.annotation.RateLimit;
import com.soprag.annotation.RateLimitType;
import com.soprag.common.ErrorCode;
import com.soprag.exception.BusinessException;
import com.soprag.model.entity.User;
import com.soprag.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.redisson.api.RRateLimiter;
import org.redisson.api.RateLimiterConfig;
import org.redisson.api.RateType;
import org.redisson.api.RedissonClient;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;

@Aspect
@Component
@Order(2)
public class RateLimitInterceptor {

    @Resource
    private RedissonClient redissonClient;

    @Resource
    private UserService userService;

    @Around("@annotation(rateLimit)")
    public Object doInterceptor(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        RequestAttributes requestAttributes = RequestContextHolder.currentRequestAttributes();
        HttpServletRequest request = ((ServletRequestAttributes) requestAttributes).getRequest();
        String key = buildKey(rateLimit.limitType(), request);
        RRateLimiter limiter = redissonClient.getRateLimiter(key);
        Duration interval = Duration.ofSeconds(rateLimit.rateInterval());
        Duration keepAlive = Duration.ofSeconds(Math.max(rateLimit.rateInterval() * 2L, 120L));
        if (limiter.isExists()) {
            RateLimiterConfig config = limiter.getConfig();
            if (config.getRate() == null
                    || config.getRate() != rateLimit.rate()
                    || config.getRateInterval() == null
                    || config.getRateInterval() != interval.toMillis()) {
                limiter.delete();
            }
        }
        limiter.trySetRate(RateType.OVERALL, rateLimit.rate(), interval, keepAlive);
        if (!limiter.tryAcquire(1)) {
            throw new BusinessException(ErrorCode.TOO_MANY_REQUESTS, rateLimit.message());
        }
        return joinPoint.proceed();
    }

    private String buildKey(RateLimitType limitType, HttpServletRequest request) {
        if (limitType == RateLimitType.IP) {
            return "rate_limit:ip:" + request.getRemoteAddr();
        }
        User user = userService.getLoginUser(request);
        return "rate_limit:user:" + user.getId();
    }
}
