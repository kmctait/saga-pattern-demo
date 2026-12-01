package com.example.sagademo.saga.choreography;

import com.example.sagademo.core.BookingEvent;
import com.example.sagademo.core.BookingEventType;
import com.example.sagademo.core.SagaStepName;
import com.example.sagademo.participants.NotificationService;
import com.example.sagademo.saga.Simulation;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import static com.example.sagademo.core.SagaStepName.NOTIFY_CUSTOMER;

@Component
public class NotificationParticipant {

    private final NotificationService notifications;
    private final BookingEventBus bus;
    private final Simulation simulation;

    public NotificationParticipant(
            NotificationService notifications,
            BookingEventBus bus,
            Simulation simulation) {
        this.notifications = notifications;
        this.bus = bus;
        this.simulation = simulation;
    }

    @EventListener
    public void onTicketIssued(BookingEvent event) {
        if (event.type() != BookingEventType.TICKET_ISSUED) {
            return;
        }
        SagaStepName step = NOTIFY_CUSTOMER;
        bus.publish(event.started(step));
        simulation.latency();
        NotificationService.Notification notification = notifications.send(event.sagaId());
        bus.publish(event.succeeded(
                BookingEventType.CUSTOMER_NOTIFIED,
                step,
                notification.message()));
    }
}
