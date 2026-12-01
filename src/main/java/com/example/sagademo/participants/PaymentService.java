package com.example.sagademo.participants;

import com.example.sagademo.core.Scenario;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Simulated payment service. Authorization is the saga pivot: once it
 * succeeds the booking must complete. Capture is idempotent and retryable.
 */
@Service
public class PaymentService {

    public record Payment(
            String sagaId,
            String reference,
            long amountCents,
            String status,
            Instant authorizedAt,
            Instant capturedAt) {

        public boolean authorized() {
            return authorizedAt != null;
        }

        public boolean captured() {
            return capturedAt != null;
        }

        public String amount() {
            return String.format(Locale.US, "$%,.2f", amountCents / 100.0);
        }
    }

    private final Map<String, Payment> payments = new ConcurrentHashMap<>();
    private final Map<String, AtomicInteger> captureAttempts = new ConcurrentHashMap<>();
    private final AtomicInteger sequence = new AtomicInteger(9000);

    public Payment authorize(String sagaId, Scenario scenario) {
        Payment existing = payments.get(sagaId);
        if (existing != null && existing.authorized()) {
            return existing;
        }
        if (!scenario.paymentApproved()) {
            throw new IllegalStateException("Card declined by the issuer (simulated)");
        }
        Payment payment = new Payment(
                sagaId,
                "PAY-" + sequence.incrementAndGet(),
                129_900,
                "AUTHORIZED",
                Instant.now(),
                null);
        Payment previous = payments.putIfAbsent(sagaId, payment);
        return previous != null ? previous : payment;
    }

    public Payment capture(String sagaId, Scenario scenario) {
        Payment existing = payments.get(sagaId);
        if (existing == null) {
            throw new IllegalStateException("Payment was not authorized");
        }
        if (existing.captured()) {
            return existing;
        }
        int attempt = captureAttempts
                .computeIfAbsent(sagaId, id -> new AtomicInteger())
                .incrementAndGet();
        if (attempt <= scenario.captureFailuresBeforeSuccess()) {
            throw new IllegalStateException("Capture timed out at the gateway (simulated attempt " + attempt + ")");
        }
        Payment captured = new Payment(
                existing.sagaId(),
                existing.reference(),
                existing.amountCents(),
                "CAPTURED",
                existing.authorizedAt(),
                Instant.now());
        payments.put(sagaId, captured);
        return captured;
    }

    public List<Payment> payments() {
        return payments.values().stream()
                .sorted(Comparator.comparing(Payment::sagaId))
                .toList();
    }

    public void clear() {
        payments.clear();
        captureAttempts.clear();
    }
}
