package com.soprag.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "sop.langfuse")
public class LangfuseProperties {

    private boolean enabled = true;

    private String host = "http://localhost:3000";

    private String projectId = "";

    private String publicKey = "";

    private String secretKey = "";
}
