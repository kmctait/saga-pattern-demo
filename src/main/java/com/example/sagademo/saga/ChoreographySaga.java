package com.example.sagademo.saga;

import com.example.sagademo.core.BookingEvent;
import com.example.sagademo.core.BookingEventType;
import com.example.sagademo.core.SagaInstance;
import com.example.sagademo.saga.choreography.BookingEventBus;
import org.springframework.stereotype.Service;

/**
 * Starts the choreographed flow by publishing a single domain event. There is
 * no central controller: each participant reacts to the event it cares about
 * and publishes the next one.
 */
@Service
public class ChoreographySaga {

    private final BookingEventBus bus;

    public ChoreographySaga(BookingEventBus bus) {
        this.bus = bus;
    }

    public void run(SagaInstance saga) {
        bus.publish(new BookingEvent(
                saga.id(),
                saga.scenario(),
                BookingEventType.BOOKING_REQUESTED,
                null,
                0,
                "Booking requested"));
    }
}
