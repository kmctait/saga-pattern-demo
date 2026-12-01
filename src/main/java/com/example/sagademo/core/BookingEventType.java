package com.example.sagademo.core;

/**
 * Domain events exchanged by choreographed participants. The tracker turns
 * them into the same step projection used by the orchestrator.
 */
public enum BookingEventType {
    BOOKING_REQUESTED,
    STEP_STARTED,
    STEP_COMPENSATING,
    FLIGHT_RESERVED,
    HOTEL_RESERVED,
    CAR_RESERVED,
    PAYMENT_AUTHORIZED,
    PAYMENT_CAPTURED,
    TICKET_ISSUED,
    CUSTOMER_NOTIFIED,
    STEP_RETRYING,
    BOOKING_FAILED,
    CAR_RELEASED,
    HOTEL_RELEASED,
    FLIGHT_RELEASED,
    COMPENSATION_FAILED,
    RETRY_EXHAUSTED
}
