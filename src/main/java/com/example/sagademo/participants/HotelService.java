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
 * Simulated hotel service. The cancellation can be made to fail so the demo
 * can show that a compensating transaction is not guaranteed to succeed.
 */
@Service
public class HotelService {

    public record Reservation(String sagaId, String reference, String roomType, Instant createdAt) {
    }

    private final Map<String, Reservation> reservations = new ConcurrentHashMap<>();
    private final AtomicInteger sequence = new AtomicInteger(5100);

    public Reservation reserve(String sagaId, Scenario scenario) {
        Reservation existing = reservations.get(sagaId);
        if (existing != null) {
            return existing;
        }
        if (!scenario.hotelAvailable()) {
            throw new IllegalStateException("No rooms available at the Midtown hotel (simulated)");
        }
        return reservations.computeIfAbsent(sagaId, id -> new Reservation(
                id,
                "HT-" + sequence.incrementAndGet(),
                "Deluxe king",
                Instant.now()));
    }

    public boolean cancel(String sagaId, Scenario scenario) {
        Reservation reservation = reservations.remove(sagaId);
        if (reservation == null) {
            return false;
        }
        if (scenario.hotelCompensationFails()) {
            reservations.put(sagaId, reservation);
            return false;
        }
        return true;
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
