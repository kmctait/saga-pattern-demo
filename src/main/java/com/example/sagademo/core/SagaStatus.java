package com.example.sagademo.core;

public enum SagaStatus {
    /** The saga is still executing. */
    RUNNING,
    /** Every step succeeded, including the retryable steps after the pivot. */
    COMPLETED,
    /** A pre-pivot step failed and every completed compensable step was rolled back. */
    COMPENSATED,
    /** A pre-pivot step failed before any compensable step had completed. */
    FAILED,
    /** A compensation failed; the system may be inconsistent and needs manual repair. */
    COMPENSATION_FAILED,
    /** The pivot succeeded but a retryable step exhausted its attempts. Never compensate here. */
    NEEDS_ATTENTION
}
