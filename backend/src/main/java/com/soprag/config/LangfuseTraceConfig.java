package com.soprag.config;

import io.micrometer.tracing.exporter.FinishedSpan;
import io.micrometer.tracing.exporter.SpanExportingPredicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LangfuseTraceConfig {

    @Bean
    public SpanExportingPredicate langfuseObservationOnly() {
        return (FinishedSpan span) -> span.getTags() != null
                && span.getTags().containsKey("langfuse.observation.type");
    }
}
