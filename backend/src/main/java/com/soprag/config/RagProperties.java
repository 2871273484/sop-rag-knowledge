package com.soprag.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "sop.rag")
public class RagProperties {

    private double faqThreshold = 0.95;

    private int rewriteMax = 2;

    private int evalMinRelevant = 3;

    private double rerankRelatedScore = 0.35;

    private int memoryWindow = 10;

    private int memoryTtlSeconds = 1800;
}
