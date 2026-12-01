package com.example.sagademo.model;

public record ComparisonResult(
        String scenario,
        String scenarioLabel,
        String verdict,
        SagaView orchestration,
        SagaView choreography) {
}
