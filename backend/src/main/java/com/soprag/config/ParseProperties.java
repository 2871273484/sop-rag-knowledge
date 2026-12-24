package com.soprag.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "sop.parse")
public class ParseProperties {

    private int maxFileSizeMb = 30;

    private int pdfPageBatchSize = 8;

    private float pdfHeaderMargin = 68f;

    private float pdfFooterMargin = 56f;

    private int scannedCharThreshold = 20;

    private String ocrUrl = "";
}
