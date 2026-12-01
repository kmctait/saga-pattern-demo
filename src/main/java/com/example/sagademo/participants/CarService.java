package com.example.sagademo.participants;

import com.example.sagademo.core.Scenario;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class CarService {

    public record Reservation(String sagaId, String reference, String vehicle, Instant createdAt) {
    }

    private final Map<String, Reservation> reservations = new ConcurrentHashMap<>();
    private final AtomicInteger sequence = new AtomicInteger(6300);

    public Reservation reserve(String sagaId, Scenario scenario) {
        Reservation existing = reservations.get(sagaId);
        if (existing != null) {
            return existing;
        }
        if (!scenario.carAvailable()) {
            throw new IllegalStateException("No cars available at the airport desk (simulated)");
        }
        return reservations.computeIfAbsent(sagaId, id -> new Reservation(
                id,
                "CR-" + sequence.incrementAndGet(),
                "Compact automatic",
                Instant.now()));
    }

    public boolean cancel(String sagaId) {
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
