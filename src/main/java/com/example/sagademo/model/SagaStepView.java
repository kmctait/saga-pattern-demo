package com.example.sagademo.model;

import com.example.sagademo.core.SagaStep;

import java.time.Instant;

public record SagaStepView(
        String name,
        String label,
        String kind,
        String status,
        int attempts,
        String detail,
        Instant startedAt,
        Instant finishedAt,
        long durationMs) {

    public static SagaStepView from(SagaStep step) {
        return new SagaStepView(
                step.name().name(),
                step.label(),
                step.kind().name(),
                step.status().name(),
                step.attempts(),
                step.detail(),
                step.startedAt(),
                step.finishedAt(),
                step.durationMs());
    }
}
