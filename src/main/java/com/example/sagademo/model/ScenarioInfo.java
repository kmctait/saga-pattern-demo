package com.example.sagademo.model;

import com.example.sagademo.core.Scenario;

public record ScenarioInfo(String id, String label, String description, String expectedOutcome) {

    public static ScenarioInfo from(Scenario scenario) {
        return new ScenarioInfo(
                scenario.name(),
                scenario.label(),
                scenario.description(),
                scenario.expectedOutcome());
    }
}
