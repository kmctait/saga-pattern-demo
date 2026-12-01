package com.example.sagademo.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Runtime knobs for the simulation. In a real saga these would be timeouts,
 * retry policies, and broker settings rather than sleeps.
 */
@ConfigurationProperties(prefix = "saga")
public record SagaProperties(long stepLatencyMs, int maxAttempts, long retryBackoffMs) {

    public SagaProperties {
        if (maxAttempts < 1) {
            maxAttempts = 1;
        }
        if (stepLatencyMs < 0) {
            stepLatencyMs = 0;
        }
        if (retryBackoffMs < 0) {
            retryBackoffMs = 0;
        }
    }
}
