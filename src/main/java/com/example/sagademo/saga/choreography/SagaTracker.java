package com.example.sagademo.saga.choreography;

import com.example.sagademo.config.SagaProperties;
import com.example.sagademo.core.BookingEvent;
import com.example.sagademo.core.BookingEventType;
import com.example.sagademo.core.SagaInstance;
import com.example.sagademo.core.SagaStatus;
import com.example.sagademo.core.SagaStep;
import com.example.sagademo.core.SagaStepName;
import com.example.sagademo.core.StepStatus;
import com.example.sagademo.saga.SagaStore;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Monitoring projection for the choreographed flow. It does not issue
 * commands; it only listens to domain events and folds them into the same
 * saga view used by the orchestrator. This is the "monitor and track sagas"
 * concern from the article.
 */
@Component
public class SagaTracker {

    private final SagaStore store;
    private final SagaProperties properties;

    public SagaTracker(SagaStore store, SagaProperties properties) {
        this.store = store;
        this.properties = properties;
    }

    @EventListener
    public void on(BookingEvent event) {
        SagaInstance saga = store.find(event.sagaId()).orElse(null);
        if (saga == null) {
            return;
        }

        switch (event.type()) {
            case BOOKING_REQUESTED -> saga.addEvent("BOOKING_REQUESTED", null, event.message());
            case STEP_STARTED -> saga.beginStep(event.step());
            case STEP_COMPENSATING -> saga.beginCompensation(event.step());
            case STEP_RETRYING -> saga.retryingStep(event.step(), event.attempt(), event.message());
            case FLIGHT_RESERVED, HOTEL_RESERVED, CAR_RESERVED,
                    PAYMENT_AUTHORIZED, PAYMENT_CAPTURED, TICKET_ISSUED ->
                    saga.succeedStep(event.step(), event.message());
            case CUSTOMER_NOTIFIED -> {
                saga.succeedStep(event.step(), event.message());
                store.complete(saga,
                        "Booking confirmed. Payment captured, tickets issued, and the customer was notified.");
            }
            case BOOKING_FAILED -> {
                saga.failStep(event.step(), event.message());
                saga.skipPending();
                saga.addEvent("SAGA_COMPENSATING", null,
                        "A pre-pivot step failed; compensating completed work");
            }
            case CAR_RELEASED, HOTEL_RELEASED, FLIGHT_RELEASED -> {
                SagaStep step = saga.step(event.step());
                if (step.status() == StepStatus.COMPENSATING) {
                    saga.compensated(event.step(), event.message());
                } else {
                    // A participant that held no reservation confirms the
                    // release without ever publishing STEP_COMPENSATING.
                    saga.addEvent("STEP_SKIPPED", event.step(), event.message());
                }
                if (event.type() == BookingEventType.FLIGHT_RELEASED) {
                    finalizeCompensation(saga);
                }
            }
            case COMPENSATION_FAILED -> {
                saga.compensationFailed(event.step(), event.message());
                String failed = saga.failedStep()
                        .map(SagaStepName::label)
                        .orElse("a step");
                store.compensationFailed(saga,
                        "Booking failed at " + failed + ". Compensation failed for "
                                + event.step().label()
                                + "; manual intervention is required.");
            }
            case RETRY_EXHAUSTED -> {
                saga.failStep(event.step(), event.message());
                store.needsAttention(saga,
                        "Payment was authorized at the pivot, but " + event.step().label()
                                + " could not be completed after " + properties.maxAttempts()
                                + " attempts. The saga must be retried or completed manually; it cannot be compensated.");
            }
        }
    }

    private void finalizeCompensation(SagaInstance saga) {
        if (saga.status() != SagaStatus.RUNNING) {
            return;
        }
        String failed = saga.failedStep()
                .map(SagaStepName::label)
                .orElse("a step");
        int compensated = saga.compensatedCount();
        if (compensated == 0) {
            store.failed(saga,
                    "Booking failed at " + failed + ". No compensable work had completed.");
        } else {
            store.compensated(saga,
                    "Booking failed at " + failed + ". "
                            + compensated + " compensable step(s) were rolled back.");
        }
    }
}
