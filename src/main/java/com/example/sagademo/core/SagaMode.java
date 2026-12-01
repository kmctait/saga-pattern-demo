package com.example.sagademo.core;

public enum SagaMode {
    ORCHESTRATION("A central orchestrator issues commands and interprets replies"),
    CHOREOGRAPHY("Participants exchange domain events without a central controller");

    private final String description;

    SagaMode(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
