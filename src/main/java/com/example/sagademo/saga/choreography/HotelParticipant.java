package com.example.sagademo.saga.choreography;

import com.example.sagademo.core.BookingEvent;
import com.example.sagademo.core.BookingEventType;
import com.example.sagademo.core.SagaStepName;
import com.example.sagademo.participants.HotelService;
import com.example.sagademo.saga.Simulation;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import static com.example.sagademo.core.SagaStepName.RESERVE_HOTEL;

/**
 * Choreography participant: reserves a hotel after the flight is reserved,
 * and cancels it when the car participant starts the compensation chain.
 */
@Component
public class HotelParticipant {

    private final HotelService hotels;
    private final BookingEventBus bus;
    private final Simulation simulation;

    public HotelParticipant(
            HotelService hotels,
            BookingEventBus bus,
            Simulation simulation) {
        this.hotels = hotels;
        this.bus = bus;
        this.simulation = simulation;
    }

    @EventListener
    public void onFlightReserved(BookingEvent event) {
        if (event.type() != BookingEventType.FLIGHT_RESERVED) {
            return;
        }
        SagaStepName step = RESERVE_HOTEL;
        bus.publish(event.started(step));
        simulation.latency();
        try {
            HotelService.Reservation reservation = hotels.reserve(event.sagaId(), event.scenario());
            bus.publish(event.succeeded(
                    BookingEventType.HOTEL_RESERVED,
                    step,
                    "Reserved " + reservation.reference() + " (" + reservation.roomType() + ")"));
        } catch (RuntimeException e) {
            bus.publish(event.failed(step, Errors.message(e)));
        }
    }

    @EventListener
    public void onCarReleased(BookingEvent event) {
        if (event.type() != BookingEventType.CAR_RELEASED) {
            return;
        }
        SagaStepName step = RESERVE_HOTEL;
        if (!hotels.isReserved(event.sagaId())) {
            bus.publish(event.succeeded(
                    BookingEventType.HOTEL_RELEASED,
                    step,
                    "No hotel reservation to cancel"));
            return;
        }
        bus.publish(event.compensating(step));
        simulation.latency();
        boolean cancelled = hotels.cancel(event.sagaId(), event.scenario());
        if (cancelled) {
            bus.publish(event.succeeded(
                    BookingEventType.HOTEL_RELEASED,
                    step,
                    "Cancelled the hotel reservation"));
        } else {
            bus.publish(event.compensationFailed(step,
                    "Hotel cancellation failed (simulated); the reservation is still held"));
        }
    }
}
