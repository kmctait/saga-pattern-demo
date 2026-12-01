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
 * Simulated airline ticketing provider. Issuing a ticket for a saga id is
 * idempotent, so the retryable saga step can safely run again after a timeout.
 */
@Service
public class TicketingService {

    public record Ticket(String sagaId, String reference, String passenger, Instant issuedAt) {
    }

    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> attempts = new ConcurrentHashMap<>();
    private final AtomicInteger sequence = new AtomicInteger(7100);

    public Ticket issue(String sagaId, Scenario scenario) {
        Ticket existing = tickets.get(sagaId);
        if (existing != null) {
            return existing;
        }
        int attempt = attempts
                .computeIfAbsent(sagaId, id -> new AtomicInteger())
                .incrementAndGet();
        if (attempt <= scenario.ticketFailuresBeforeSuccess()) {
            throw new IllegalStateException("Ticketing provider unavailable (simulated attempt " + attempt + ")");
        }
        Ticket ticket = new Ticket(sagaId, "TIX-" + sequence.incrementAndGet(), "Kevin M.", Instant.now());
        Ticket previous = tickets.putIfAbsent(sagaId, ticket);
        return previous != null ? previous : ticket;
    }

    public List<Ticket> tickets() {
        return tickets.values().stream()
                .sorted(Comparator.comparing(Ticket::sagaId))
                .toList();
    }

    public void clear() {
        tickets.clear();
        attempts.clear();
    }
}
