package com.example.sagademo.saga.choreography;

import com.example.sagademo.core.BookingEvent;
import com.example.sagademo.core.BookingEventType;
import com.example.sagademo.core.SagaStepName;
import com.example.sagademo.participants.FlightService;
import com.example.sagademo.saga.Simulation;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import static com.example.sagademo.core.SagaStepName.RESERVE_FLIGHT;

/**
 * Choreography participant: reserves a flight when a booking is requested,
 * and releases it when a downstream participant signals a failure.
 */
@Component
public class FlightParticipant {

    private final FlightService flights;
    private final BookingEventBus bus;
    private final Simulation simulation;

    public FlightParticipant(
            FlightService flights,
            BookingEventBus bus,
            Simulation simulation) {
        this.flights = flights;
        this.bus = bus;
        this.simulation = simulation;
    }

    @EventListener
    public void onBookingRequested(BookingEvent event) {
        if (event.type() != BookingEventType.BOOKING_REQUESTED) {
            return;
        }
        SagaStepName step = RESERVE_FLIGHT;
        bus.publish(event.started(step));
        simulation.latency();
        try {
            FlightService.Reservation reservation = flights.reserve(event.sagaId(), event.scenario());
            bus.publish(event.succeeded(
                    BookingEventType.FLIGHT_RESERVED,
                    step,
                    "Reserved " + reservation.reference() + " (" + reservation.route() + ")"));
        } catch (RuntimeException e) {
            bus.publish(event.failed(step, Errors.message(e)));
        }
    }

    @EventListener
    public void onCompensationSignal(BookingEvent event) {
        if (event.type() != BookingEventType.HOTEL_RELEASED
                && event.type() != BookingEventType.COMPENSATION_FAILED) {
            return;
        }
        SagaStepName step = RESERVE_FLIGHT;
        if (!flights.isReserved(event.sagaId())) {
            bus.publish(event.succeeded(
                    BookingEventType.FLIGHT_RELEASED,
                    step,
                    "No flight reservation to release"));
            return;
        }
        bus.publish(event.compensating(step));
        simulation.latency();
        boolean released = flights.release(event.sagaId());
        bus.publish(event.succeeded(
                BookingEventType.FLIGHT_RELEASED,
                step,
                released ? "Released the flight reservation" : "Flight reservation was already released"));
    }
}
