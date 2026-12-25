package com.soprag.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

    RateLimitType limitType() default RateLimitType.USER;

    int rate() default 10;

    int rateInterval() default 60;

    String message() default "AI 对话请求过于频繁，请稍后再试";
}
