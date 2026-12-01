package com.example.sagademo.model;

import java.util.Map;

public record MetricsSnapshot(
        int totalSagas,
        Map<String, Integer> byStatus,
        Map<String, Integer> byMode,
        int completed,
        int compensated,
        int failed,
        int compensationFailed,
        int needsAttention,
        int compensations,
        int retries) {
}
