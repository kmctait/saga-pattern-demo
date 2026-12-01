package com.example.sagademo.saga.choreography;

import com.example.sagademo.config.SagaProperties;
import com.example.sagademo.core.BookingEvent;
import com.example.sagademo.core.BookingEventType;
import com.example.sagademo.core.SagaStepName;
import com.example.sagademo.participants.PaymentService;
import com.example.sagademo.saga.Simulation;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import static com.example.sagademo.core.SagaStepName.AUTHORIZE_PAYMENT;
import static com.example.sagademo.core.SagaStepName.CAPTURE_PAYMENT;

/**
 * Choreography participant: authorizes the payment at the pivot and then
 * captures it with idempotent retries. A declined authorization publishes a
 * failure event, which starts the compensation chain.
 */
@Component
public class PaymentParticipant {

    private final PaymentService payments;
    private final BookingEventBus bus;
    private final Simulation simulation;
    private final SagaProperties properties;

    public PaymentParticipant(
            PaymentService payments,
            BookingEventBus bus,
            Simulation simulation,
            SagaProperties properties) {
        this.payments = payments;
        this.bus = bus;
        this.simulation = simulation;
        this.properties = properties;
    }

    @EventListener
    public void onCarReserved(BookingEvent event) {
        if (event.type() != BookingEventType.CAR_RESERVED) {
            return;
        }
        SagaStepName pivot = AUTHORIZE_PAYMENT;
        bus.publish(event.started(pivot));
        simulation.latency();

        PaymentService.Payment payment;
        try {
            payment = payments.authorize(event.sagaId(), event.scenario());
        } catch (RuntimeException e) {
            bus.publish(event.failed(pivot, Errors.message(e)));
            return;
        }
        bus.publish(event.succeeded(
                BookingEventType.PAYMENT_AUTHORIZED,
                pivot,
                "Authorized " + payment.reference() + " for " + payment.amount()));

        capture(event);
    }

    private void capture(BookingEvent event) {
        SagaStepName step = CAPTURE_PAYMENT;
        int maxAttempts = properties.maxAttempts();
        bus.publish(event.started(step));
        RuntimeException last = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (attempt > 1) {
                bus.publish(event.retrying(step, attempt, Errors.message(last)));
            }
            simulation.latency();
            try {
                PaymentService.Payment payment = payments.capture(event.sagaId(), event.scenario());
                bus.publish(event.succeeded(
                        BookingEventType.PAYMENT_CAPTURED,
                        step,
                        "Captured " + payment.reference()));
                return;
            } catch (RuntimeException e) {
                last = e;
                if (attempt < maxAttempts) {
                    simulation.backoff(attempt);
                }
            }
        }
        bus.publish(event.retryExhausted(step,
                "Capture failed after " + maxAttempts + " attempts: " + Errors.message(last)));
    }
}
