package com.example.sagademo.core;

import java.time.Duration;
import java.time.Instant;

public class SagaStep {

    private final SagaStepName name;
    private StepStatus status = StepStatus.PENDING;
    private int attempts;
    private String detail = "Waiting";
    private Instant startedAt;
    private Instant finishedAt;

    SagaStep(SagaStepName name) {
        this.name = name;
    }

    public SagaStepName name() {
        return name;
    }

    public String label() {
        return name.label();
    }

    public StepKind kind() {
        return name.kind();
    }

    public StepStatus status() {
        return status;
    }

    public int attempts() {
        return attempts;
    }

    public String detail() {
        return detail;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Instant finishedAt() {
        return finishedAt;
    }

    public long durationMs() {
        if (startedAt == null) {
            return 0;
        }
        Instant end = finishedAt != null ? finishedAt : Instant.now();
        return Math.max(0, Duration.between(startedAt, end).toMillis());
    }

    void markRunning() {
        status = StepStatus.RUNNING;
        attempts = Math.max(attempts, 1);
        startedAt = Instant.now();
        finishedAt = null;
        detail = "Running";
    }

    void markRetrying(int attempt, String reason) {
        status = StepStatus.RETRYING;
        attempts = attempt;
        detail = reason;
    }

    void markSucceeded(String detail) {
        status = StepStatus.SUCCEEDED;
        this.detail = detail;
        finishedAt = Instant.now();
    }

    void markFailed(String detail) {
        status = StepStatus.FAILED;
        this.detail = detail;
        finishedAt = Instant.now();
    }

    void markCompensating() {
        status = StepStatus.COMPENSATING;
        detail = "Compensating";
    }

    void markCompensated(String detail) {
        status = StepStatus.COMPENSATED;
        this.detail = detail;
        finishedAt = Instant.now();
    }

    void markCompensationFailed(String detail) {
        status = StepStatus.COMPENSATION_FAILED;
        this.detail = detail;
        finishedAt = Instant.now();
    }

    void markSkipped() {
        status = StepStatus.SKIPPED;
        detail = "Skipped because the saga failed earlier";
    }
}
