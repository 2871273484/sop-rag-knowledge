package com.soprag.rag;

import com.soprag.service.DocumentPermissionService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Order(20)
public class PermissionBootstrap implements ApplicationRunner {

    @Resource
    private DocumentPermissionService documentPermissionService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            documentPermissionService.ensureDefaultAcl();
        } catch (Exception e) {
            log.warn("文档岗位授权初始化跳过: {}", e.getMessage());
        }
    }
}
