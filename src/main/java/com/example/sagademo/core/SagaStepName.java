package com.example.sagademo.core;

public enum SagaStepName {
    RESERVE_FLIGHT("Reserve flight", StepKind.COMPENSABLE),
    RESERVE_HOTEL("Reserve hotel", StepKind.COMPENSABLE),
    RESERVE_CAR("Reserve car", StepKind.COMPENSABLE),
    AUTHORIZE_PAYMENT("Authorize payment", StepKind.PIVOT),
    CAPTURE_PAYMENT("Capture payment", StepKind.RETRYABLE),
    ISSUE_TICKETS("Issue tickets", StepKind.RETRYABLE),
    NOTIFY_CUSTOMER("Notify customer", StepKind.RETRYABLE);

    private final String label;
    private final StepKind kind;

    SagaStepName(String label, StepKind kind) {
        this.label = label;
        this.kind = kind;
    }

    public String label() {
        return label;
    }

    public StepKind kind() {
        return kind;
    }
}
