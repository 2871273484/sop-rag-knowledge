package com.soprag.schedule;

import com.soprag.config.DocumentUpdateProperties;
import com.soprag.model.vo.DocumentUpdateScanVO;
import com.soprag.service.DocumentUpdateService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class DocumentUpdateScheduler {

    @Resource
    private DocumentUpdateProperties updateProperties;

    @Resource
    private DocumentUpdateService documentUpdateService;

    @Scheduled(cron = "${sop.update.scan-cron:0 0 2 * * ?}")
    public void nightScan() {
        if (!updateProperties.isEnabled()) {
            return;
        }
        log.info("开始夜间扫描 SOP 更新目录");
        DocumentUpdateScanVO result = documentUpdateService.scanInbox(null);
        log.info("夜间扫描结束: scanned={}, updated={}, ingested={}, skipped={}, failed={}",
                result.getScanned(), result.getUpdated(), result.getIngested(), result.getSkipped(), result.getFailed());
        if (result.getFailed() > 0) {
            log.error("SOP 更新失败告警: 本轮有 {} 份文件更新失败，请第二天检查后重跑", result.getFailed());
        }
    }
}
