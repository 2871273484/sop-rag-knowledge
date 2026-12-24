package com.soprag.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "sop.embed")
public class EmbedProperties {

    private String url = "http://127.0.0.1:8081";

    private String model = "bge-m3";

    private int dimensions = 1024;

    private int batchSize = 8;

    private int timeoutSeconds = 120;

    private int parentMaxTokens = 800;

    private int childMaxTokens = 400;

    private int childOverlapTokens = 50;
}
