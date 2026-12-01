package com.example.sagademo.participants;

import com.example.sagademo.core.Scenario;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simulated flight service with its own in-memory database. Reserving is
 * idempotent per saga id, which is what lets a retried command return the same
 * reservation instead of creating a duplicate.
 */
@Service
public class FlightService {

    public record Reservation(String sagaId, String reference, String route, Instant createdAt) {
    }

    private final Map<String, Reservation> reservations = new ConcurrentHashMap<>();
    private final AtomicInteger sequence = new AtomicInteger(4200);

    public Reservation reserve(String sagaId, Scenario scenario) {
        Reservation existing = reservations.get(sagaId);
        if (existing != null) {
            return existing;
        }
        if (!scenario.flightAvailable()) {
            throw new IllegalStateException("No seats available on LHR-JFK (simulated)");
        }
        return reservations.computeIfAbsent(sagaId, id -> new Reservation(
                id,
                "FL-" + sequence.incrementAndGet(),
                "LHR-JFK",
                Instant.now()));
    }

    public boolean release(String sagaId) {
        return reservations.remove(sagaId) != null;
    }

    public boolean isReserved(String sagaId) {
        return reservations.containsKey(sagaId);
    }

    public List<Reservation> reservations() {
        return reservations.values().stream()
                .sorted(Comparator.comparing(Reservation::sagaId))
                .toList();
    }

    public void clear() {
        reservations.clear();
    }
}
