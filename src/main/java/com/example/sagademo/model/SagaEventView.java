package com.example.sagademo.model;

import com.example.sagademo.core.SagaEvent;

import java.time.Instant;

public record SagaEventView(long sequence, Instant at, String type, String step, String message) {

    public static SagaEventView from(SagaEvent event) {
        return new SagaEventView(
                event.sequence(), event.at(), event.type(), event.step(), event.message());
    }
}
