package com.example.sagademo.saga.choreography;

import com.example.sagademo.config.SagaProperties;
import com.example.sagademo.core.BookingEvent;
import com.example.sagademo.core.BookingEventType;
import com.example.sagademo.core.SagaStepName;
import com.example.sagademo.participants.TicketingService;
import com.example.sagademo.saga.Simulation;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import static com.example.sagademo.core.SagaStepName.ISSUE_TICKETS;

/**
 * Choreography participant: issues the ticket after the payment is captured.
 * This runs after the pivot, so it retries instead of compensating.
 */
@Component
public class TicketingParticipant {

    private final TicketingService ticketing;
    private final BookingEventBus bus;
    private final Simulation simulation;
    private final SagaProperties properties;

    public TicketingParticipant(
            TicketingService ticketing,
            BookingEventBus bus,
            Simulation simulation,
            SagaProperties properties) {
        this.ticketing = ticketing;
        this.bus = bus;
        this.simulation = simulation;
        this.properties = properties;
    }

    @EventListener
    public void onPaymentCaptured(BookingEvent event) {
        if (event.type() != BookingEventType.PAYMENT_CAPTURED) {
            return;
        }
        SagaStepName step = ISSUE_TICKETS;
        int maxAttempts = properties.maxAttempts();
        bus.publish(event.started(step));
        RuntimeException last = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (attempt > 1) {
                bus.publish(event.retrying(step, attempt, Errors.message(last)));
            }
            simulation.latency();
            try {
                TicketingService.Ticket ticket = ticketing.issue(event.sagaId(), event.scenario());
                bus.publish(event.succeeded(
                        BookingEventType.TICKET_ISSUED,
                        step,
                        "Issued ticket " + ticket.reference()));
                return;
            } catch (RuntimeException e) {
                last = e;
                if (attempt < maxAttempts) {
                    simulation.backoff(attempt);
                }
            }
        }
        bus.publish(event.retryExhausted(step,
                "Ticketing failed after " + maxAttempts + " attempts: " + Errors.message(last)));
    }
}
