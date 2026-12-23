package com.soprag.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("dev")
public class Knife4jConfig {

    @Bean
    public OpenAPI sopRagOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SOP 智能问答系统")
                        .description("后端接口文档")
                        .version("0.1.0"));
    }

    @Bean
    public GroupedOpenApi sopRagApi() {
        return GroupedOpenApi.builder()
                .group("default")
                .packagesToScan("com.soprag.controller")
                .build();
    }
}
