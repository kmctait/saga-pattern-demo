package com.example.sagademo.saga.choreography;

import com.example.sagademo.core.BookingEvent;
import com.example.sagademo.core.BookingEventType;
import com.example.sagademo.core.SagaStepName;
import com.example.sagademo.participants.CarService;
import com.example.sagademo.saga.Simulation;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import static com.example.sagademo.core.SagaStepName.RESERVE_CAR;

/**
 * Choreography participant: reserves a car after the hotel is reserved, and
 * starts the compensation chain when any later step publishes a failure.
 */
@Component
public class CarParticipant {

    private final CarService cars;
    private final BookingEventBus bus;
    private final Simulation simulation;

    public CarParticipant(
            CarService cars,
            BookingEventBus bus,
            Simulation simulation) {
        this.cars = cars;
        this.bus = bus;
        this.simulation = simulation;
    }

    @EventListener
    public void onHotelReserved(BookingEvent event) {
        if (event.type() != BookingEventType.HOTEL_RESERVED) {
            return;
        }
        SagaStepName step = RESERVE_CAR;
        bus.publish(event.started(step));
        simulation.latency();
        try {
            CarService.Reservation reservation = cars.reserve(event.sagaId(), event.scenario());
            bus.publish(event.succeeded(
                    BookingEventType.CAR_RESERVED,
                    step,
                    "Reserved " + reservation.reference() + " (" + reservation.vehicle() + ")"));
        } catch (RuntimeException e) {
            bus.publish(event.failed(step, Errors.message(e)));
        }
    }

    @EventListener
    public void onBookingFailed(BookingEvent event) {
        if (event.type() != BookingEventType.BOOKING_FAILED) {
            return;
        }
        SagaStepName step = RESERVE_CAR;
        if (!cars.isReserved(event.sagaId())) {
            bus.publish(event.succeeded(
                    BookingEventType.CAR_RELEASED,
                    step,
                    "No car reservation to cancel"));
            return;
        }
        bus.publish(event.compensating(step));
        simulation.latency();
        cars.cancel(event.sagaId());
        bus.publish(event.succeeded(
                BookingEventType.CAR_RELEASED,
                step,
                "Cancelled the car reservation"));
    }
}
