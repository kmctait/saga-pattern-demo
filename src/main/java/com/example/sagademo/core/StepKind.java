package com.example.sagademo.core;

public enum StepKind {
    /** Can be undone by a compensating transaction before the pivot. */
    COMPENSABLE,
    /** Point of no return: after it succeeds the saga must run to completion. */
    PIVOT,
    /** Runs after the pivot; idempotent and safe to retry. */
    RETRYABLE
}
