package com.example.sagademo.saga;

import com.example.sagademo.core.SagaInstance;
import com.example.sagademo.core.SagaMode;
import com.example.sagademo.core.SagaStatus;
import com.example.sagademo.core.Scenario;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Deque;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * In-memory saga log. A production implementation would persist the saga
 * state and the outbound commands in the same transaction (transactional
 * outbox) so a crash cannot lose a step.
 */
@Service
public class SagaStore {

    private final Map<String, SagaInstance> sagas = new ConcurrentHashMap<>();
    private final Deque<String> order = new ConcurrentLinkedDeque<>();

    public SagaInstance create(SagaMode mode, Scenario scenario) {
        SagaInstance saga = new SagaInstance(
                UUID.randomUUID().toString(), mode, scenario, Instant.now());
        sagas.put(saga.id(), saga);
        order.addFirst(saga.id());
        saga.addEvent("SAGA_STARTED", null,
                mode.name() + " saga started for scenario " + scenario.label());
        return saga;
    }

    public Optional<SagaInstance> find(String id) {
        return Optional.ofNullable(sagas.get(id));
    }

    public List<SagaInstance> recent(int limit) {
        return order.stream()
                .limit(Math.max(0, limit))
                .map(sagas::get)
                .filter(Objects::nonNull)
                .toList();
    }

    public List<SagaInstance> all() {
        return order.stream()
                .map(sagas::get)
                .filter(Objects::nonNull)
                .toList();
    }

    public void complete(SagaInstance saga, String outcome) {
        saga.finish(SagaStatus.COMPLETED, outcome);
    }

    public void compensated(SagaInstance saga, String outcome) {
        saga.finish(SagaStatus.COMPENSATED, outcome);
    }

    public void failed(SagaInstance saga, String outcome) {
        saga.finish(SagaStatus.FAILED, outcome);
    }

    public void compensationFailed(SagaInstance saga, String outcome) {
        saga.finish(SagaStatus.COMPENSATION_FAILED, outcome);
    }

    public void needsAttention(SagaInstance saga, String outcome) {
        saga.finish(SagaStatus.NEEDS_ATTENTION, outcome);
    }

    public void clear() {
        sagas.clear();
        order.clear();
    }
}
