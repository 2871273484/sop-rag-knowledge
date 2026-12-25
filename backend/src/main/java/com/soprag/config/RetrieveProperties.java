package com.soprag.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "sop.retrieve")
public class RetrieveProperties {

    private int denseTopK = 20;

    private double denseMinScore = 0.5;

    private int sparseTopK = 20;

    private int rrfK = 60;

    private int rerankCandidates = 20;

    private int finalTopK = 5;

    private int rerankTimeoutSeconds = 60;
}
