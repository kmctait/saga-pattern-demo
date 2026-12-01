package com.example.sagademo.core;

import java.time.Instant;

public record SagaEvent(long sequence, Instant at, String type, String step, String message) {
}
