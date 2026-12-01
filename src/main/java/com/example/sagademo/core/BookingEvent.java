package com.example.sagademo.core;

/**
 * A message on the in-process event bus. In production this would be a broker
 * message (for example an Azure Service Bus or Kafka record) with the saga id
 * as the partition/correlation key.
 */
public record BookingEvent(
        String sagaId,
        Scenario scenario,
        BookingEventType type,
        SagaStepName step,
        int attempt,
        String message) {

    public BookingEvent started(SagaStepName step) {
        return new BookingEvent(sagaId, scenario, BookingEventType.STEP_STARTED, step, 0,
                step.label() + " started");
    }

    public BookingEvent succeeded(BookingEventType type, SagaStepName step, String message) {
        return new BookingEvent(sagaId, scenario, type, step, 0, message);
    }

    public BookingEvent retrying(SagaStepName step, int attempt, String message) {
        return new BookingEvent(sagaId, scenario, BookingEventType.STEP_RETRYING, step, attempt, message);
    }

    public BookingEvent failed(SagaStepName step, String message) {
        return new BookingEvent(sagaId, scenario, BookingEventType.BOOKING_FAILED, step, 0, message);
    }

    public BookingEvent retryExhausted(SagaStepName step, String message) {
        return new BookingEvent(sagaId, scenario, BookingEventType.RETRY_EXHAUSTED, step, 0, message);
    }

    public BookingEvent compensating(SagaStepName step) {
        return new BookingEvent(sagaId, scenario, BookingEventType.STEP_COMPENSATING, step, 0,
                "Compensating " + step.label().toLowerCase());
    }

    public BookingEvent compensationFailed(SagaStepName step, String message) {
        return new BookingEvent(sagaId, scenario, BookingEventType.COMPENSATION_FAILED, step, 0, message);
    }
}
