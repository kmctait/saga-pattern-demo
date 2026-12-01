package com.example.sagademo.saga.choreography;

import com.example.sagademo.core.BookingEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Small in-process stand-in for a message broker.
 *
 * <p>Spring's synchronous event multicaster dispatches a nested event as soon
 * as a listener publishes it. That can reorder a choreography: a downstream
 * participant can start the compensation chain before the upstream listener
 * has finished handling the event that triggered it. A real broker delivers
 * messages in order and does not re-enter a consumer, so this bus queues
 * published events and drains them one at a time.</p>
 */
@Component
public class BookingEventBus {

    private final ApplicationEventPublisher publisher;
    private final Queue<BookingEvent> queue = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean draining = new AtomicBoolean();

    public BookingEventBus(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    /**
     * Enqueues an event and drains the queue on the calling thread. Events
     * published by listeners are appended to the same queue and handled after
     * the current event has been delivered to every listener.
     */
    public void publish(BookingEvent event) {
        queue.add(event);
        if (!draining.compareAndSet(false, true)) {
            return;
        }
        try {
            BookingEvent next;
            while ((next = queue.poll()) != null) {
                publisher.publishEvent(next);
            }
        } finally {
            draining.set(false);
        }
    }
}
