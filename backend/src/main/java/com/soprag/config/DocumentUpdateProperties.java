package com.soprag.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "sop.update")
public class DocumentUpdateProperties {

    private boolean enabled = true;

    private String inboxDir = "../docs/sop-inbox";

    private String scanCron = "0 0 2 * * ?";
}
