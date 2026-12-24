package com.soprag.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties({ParseProperties.class, EmbedProperties.class})
public class ParseConfig {
}
