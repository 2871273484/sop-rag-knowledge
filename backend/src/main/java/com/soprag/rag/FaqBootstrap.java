package com.soprag.rag;

import com.soprag.service.FaqService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class FaqBootstrap implements ApplicationRunner {

    @Resource
    private FaqService faqService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            faqService.ensureReady();
        } catch (Exception e) {
            log.warn("FAQ 初始化跳过: {}", e.getMessage());
        }
    }
}
