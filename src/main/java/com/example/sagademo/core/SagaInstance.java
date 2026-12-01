package com.example.sagademo.core;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Mutable saga state. Both implementation styles update the same projection so
 * the dashboard and the API can show them side by side. All mutations are
 * synchronized because a real orchestrator or tracker would be concurrent.
 */
public class SagaInstance {

    private final String id;
    private final SagaMode mode;
    private final Scenario scenario;
    private final Instant startedAt;
    private final List<SagaStep> steps;
    private final List<SagaEvent> events = new ArrayList<>();

    private SagaStatus status = SagaStatus.RUNNING;
    private String outcome = "Saga is running";
    private Instant finishedAt;
    private long sequence;

    public SagaInstance(String id, SagaMode mode, Scenario scenario, Instant startedAt) {
        this.id = id;
        this.mode = mode;
        this.scenario = scenario;
        this.startedAt = startedAt;
        this.steps = Arrays.stream(SagaStepName.values())
                .map(SagaStep::new)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    public String id() {
        return id;
    }

    public SagaMode mode() {
        return mode;
    }

    public Scenario scenario() {
        return scenario;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public synchronized SagaStatus status() {
        return status;
    }

    public synchronized String outcome() {
        return outcome;
    }

    public synchronized Instant finishedAt() {
        return finishedAt;
    }

    public synchronized List<SagaStep> steps() {
        return List.copyOf(steps);
    }

    public synchronized List<SagaEvent> events() {
        return List.copyOf(events);
    }

    public synchronized SagaStep step(SagaStepName name) {
        return steps.stream()
                .filter(step -> step.name() == name)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown step " + name));
    }

    public synchronized Optional<SagaStepName> failedStep() {
        return steps.stream()
                .filter(step -> step.status() == StepStatus.FAILED)
                .map(SagaStep::name)
                .findFirst();
    }

    public synchronized int compensatedCount() {
        return (int) steps.stream()
                .filter(step -> step.status() == StepStatus.COMPENSATED)
                .count();
    }

    public synchronized void addEvent(String type, SagaStepName step, String message) {
        events.add(new SagaEvent(++sequence, Instant.now(), type, step == null ? null : step.name(), message));
    }

    public synchronized void beginStep(SagaStepName name) {
        SagaStep step = step(name);
        step.markRunning();
        addEvent("STEP_STARTED", name, name.label() + " started");
    }

    public synchronized void retryingStep(SagaStepName name, int attempt, String reason) {
        SagaStep step = step(name);
        step.markRetrying(attempt, reason);
        addEvent("STEP_RETRYING", name, "Attempt " + attempt + " failed: " + reason);
    }

    public synchronized void succeedStep(SagaStepName name, String detail) {
        SagaStep step = step(name);
        step.markSucceeded(detail);
        addEvent("STEP_SUCCEEDED", name, detail);
    }

    public synchronized void failStep(SagaStepName name, String detail) {
        SagaStep step = step(name);
        step.markFailed(detail);
        addEvent("STEP_FAILED", name, detail);
    }

    public synchronized void beginCompensation(SagaStepName name) {
        SagaStep step = step(name);
        step.markCompensating();
        addEvent("STEP_COMPENSATING", name, "Compensating " + name.label().toLowerCase());
    }

    public synchronized void compensated(SagaStepName name, String detail) {
        SagaStep step = step(name);
        step.markCompensated(detail);
        addEvent("STEP_COMPENSATED", name, detail);
    }

    public synchronized void compensationFailed(SagaStepName name, String detail) {
        SagaStep step = step(name);
        step.markCompensationFailed(detail);
        addEvent("COMPENSATION_FAILED", name, detail);
    }

    public synchronized void skipPending() {
        for (SagaStep step : steps) {
            if (step.status() == StepStatus.PENDING) {
                step.markSkipped();
            }
        }
    }

    public synchronized void finish(SagaStatus newStatus, String newOutcome) {
        if (status != SagaStatus.RUNNING) {
            return;
        }
        status = newStatus;
        outcome = newOutcome;
        finishedAt = Instant.now();
        addEvent("SAGA_" + newStatus.name(), null, newOutcome);
    }
}
