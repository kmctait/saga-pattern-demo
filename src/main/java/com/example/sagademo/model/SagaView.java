package com.example.sagademo.model;

import com.example.sagademo.core.SagaInstance;
import com.example.sagademo.core.SagaStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

public record SagaView(
        String id,
        String mode,
        String scenario,
        String scenarioLabel,
        String status,
        boolean success,
        boolean needsAttention,
        String outcome,
        Instant startedAt,
        Instant finishedAt,
        long durationMs,
        List<SagaStepView> steps,
        List<SagaEventView> events) {

    public static SagaView from(SagaInstance saga) {
        synchronized (saga) {
            Instant end = saga.finishedAt() != null ? saga.finishedAt() : Instant.now();
            return new SagaView(
                    saga.id(),
                    saga.mode().name(),
                    saga.scenario().name(),
                    saga.scenario().label(),
                    saga.status().name(),
                    saga.status() == SagaStatus.COMPLETED,
                    saga.status() == SagaStatus.NEEDS_ATTENTION,
                    saga.outcome(),
                    saga.startedAt(),
                    saga.finishedAt(),
                    Math.max(0, Duration.between(saga.startedAt(), end).toMillis()),
                    saga.steps().stream().map(SagaStepView::from).toList(),
                    saga.events().stream().map(SagaEventView::from).toList());
        }
    }
}
