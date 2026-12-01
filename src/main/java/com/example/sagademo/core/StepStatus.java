package com.example.sagademo.core;

public enum StepStatus {
    PENDING,
    RUNNING,
    RETRYING,
    SUCCEEDED,
    FAILED,
    COMPENSATING,
    COMPENSATED,
    COMPENSATION_FAILED,
    SKIPPED
}
