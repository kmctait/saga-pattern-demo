package com.example.sagademo.saga;

import com.example.sagademo.config.SagaProperties;
import org.springframework.stereotype.Component;

/**
 * Stand-in for network latency. Tests set both properties to zero.
 */
@Component
public class Simulation {

    private final SagaProperties properties;

    public Simulation(SagaProperties properties) {
        this.properties = properties;
    }

    public void latency() {
        sleep(properties.stepLatencyMs());
    }

    public void backoff(int attempt) {
        sleep(properties.retryBackoffMs() * Math.max(1, attempt));
    }

    private void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Simulation was interrupted", e);
        }
    }
}
