package com.example.sagademo.service;

import com.example.sagademo.core.SagaInstance;
import com.example.sagademo.core.SagaMode;
import com.example.sagademo.core.SagaStatus;
import com.example.sagademo.core.Scenario;
import com.example.sagademo.core.StepStatus;
import com.example.sagademo.model.ComparisonResult;
import com.example.sagademo.model.MetricsSnapshot;
import com.example.sagademo.model.ParticipantSnapshot;
import com.example.sagademo.model.SagaView;
import com.example.sagademo.participants.CarService;
import com.example.sagademo.participants.FlightService;
import com.example.sagademo.participants.HotelService;
import com.example.sagademo.participants.NotificationService;
import com.example.sagademo.participants.PaymentService;
import com.example.sagademo.participants.TicketingService;
import com.example.sagademo.saga.ChoreographySaga;
import com.example.sagademo.saga.SagaOrchestrator;
import com.example.sagademo.saga.SagaStore;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Application service behind the dashboard and the REST API. It chooses the
 * saga implementation, folds the resulting state into view models, and keeps
 * the demo's simulated participant databases in sync with the reset button.
 */
@Service
public class SagaDemoService {

    private final SagaStore store;
    private final SagaOrchestrator orchestrator;
    private final ChoreographySaga choreography;
    private final FlightService flights;
    private final HotelService hotels;
    private final CarService cars;
    private final PaymentService payments;
    private final TicketingService ticketing;
    private final NotificationService notifications;

    public SagaDemoService(
            SagaStore store,
            SagaOrchestrator orchestrator,
            ChoreographySaga choreography,
            FlightService flights,
            HotelService hotels,
            CarService cars,
            PaymentService payments,
            TicketingService ticketing,
            NotificationService notifications) {
        this.store = store;
        this.orchestrator = orchestrator;
        this.choreography = choreography;
        this.flights = flights;
        this.hotels = hotels;
        this.cars = cars;
        this.payments = payments;
        this.ticketing = ticketing;
        this.notifications = notifications;
    }

    /**
     * Runs one saga synchronously. The simulated participants share the JVM,
     * so a completed saga is ready to read as soon as this method returns.
     */
    public SagaView run(SagaMode mode, Scenario scenario) {
        SagaInstance saga = store.create(mode, scenario);
        if (mode == SagaMode.ORCHESTRATION) {
            orchestrator.run(saga);
        } else {
            choreography.run(saga);
        }
        return SagaView.from(saga);
    }

    /**
     * Runs the same scenario through both implementations so the dashboard can
     * show that the coordination style changes, but the business outcome does
     * not have to.
     */
    public ComparisonResult compare(Scenario scenario) {
        SagaView orchestration = run(SagaMode.ORCHESTRATION, scenario);
        SagaView choreographyView = run(SagaMode.CHOREOGRAPHY, scenario);
        return new ComparisonResult(
                scenario.name(),
                scenario.label(),
                verdict(scenario, orchestration, choreographyView),
                orchestration,
                choreographyView);
    }

    public List<ComparisonResult> compareAll() {
        return Arrays.stream(Scenario.values())
                .map(this::compare)
                .toList();
    }

    public List<SagaView> recent(int limit) {
        return store.recent(limit).stream()
                .map(SagaView::from)
                .toList();
    }

    public SagaView view(String id) {
        return store.find(id)
                .map(SagaView::from)
                .orElseThrow(() -> new IllegalArgumentException("Unknown saga: " + id));
    }

    public MetricsSnapshot metrics() {
        List<SagaInstance> sagas = store.all();

        Map<String, Integer> byStatus = new LinkedHashMap<>();
        for (SagaStatus status : SagaStatus.values()) {
            byStatus.put(status.name(), 0);
        }
        Map<String, Integer> byMode = new LinkedHashMap<>();
        for (SagaMode mode : SagaMode.values()) {
            byMode.put(mode.name(), 0);
        }

        int compensations = 0;
        int retries = 0;
        for (SagaInstance saga : sagas) {
            byStatus.merge(saga.status().name(), 1, Integer::sum);
            byMode.merge(saga.mode().name(), 1, Integer::sum);
            compensations += saga.compensatedCount();
            retries += (int) saga.events().stream()
                    .filter(event -> "STEP_RETRYING".equals(event.type()))
                    .count();
        }

        return new MetricsSnapshot(
                sagas.size(),
                byStatus,
                byMode,
                byStatus.getOrDefault(SagaStatus.COMPLETED.name(), 0),
                byStatus.getOrDefault(SagaStatus.COMPENSATED.name(), 0),
                byStatus.getOrDefault(SagaStatus.FAILED.name(), 0),
                byStatus.getOrDefault(SagaStatus.COMPENSATION_FAILED.name(), 0),
                byStatus.getOrDefault(SagaStatus.NEEDS_ATTENTION.name(), 0),
                compensations,
                retries);
    }

    /**
     * Snapshot of the simulated services' own data. These records are the
     * "local transactions" a real saga would spread across databases.
     */
    public List<ParticipantSnapshot> participants() {
        return List.of(
                new ParticipantSnapshot(
                        "Flight",
                        flights.reservations().size(),
                        flights.reservations().stream()
                                .map(r -> r.reference() + " · " + r.route() + " · saga " + shortId(r.sagaId()))
                                .toList()),
                new ParticipantSnapshot(
                        "Hotel",
                        hotels.reservations().size(),
                        hotels.reservations().stream()
                                .map(r -> r.reference() + " · " + r.roomType() + " · saga " + shortId(r.sagaId()))
                                .toList()),
                new ParticipantSnapshot(
                        "Car",
                        cars.reservations().size(),
                        cars.reservations().stream()
                                .map(r -> r.reference() + " · " + r.vehicle() + " · saga " + shortId(r.sagaId()))
                                .toList()),
                new ParticipantSnapshot(
                        "Payment",
                        payments.payments().size(),
                        payments.payments().stream()
                                .map(p -> p.reference() + " · " + p.amount() + " · " + p.status()
                                        + " · saga " + shortId(p.sagaId()))
                                .toList()),
                new ParticipantSnapshot(
                        "Ticketing",
                        ticketing.tickets().size(),
                        ticketing.tickets().stream()
                                .map(t -> t.reference() + " · " + t.passenger() + " · saga " + shortId(t.sagaId()))
                                .toList()),
                new ParticipantSnapshot(
                        "Notification",
                        notifications.notifications().size(),
                        notifications.notifications().stream()
                                .map(n -> n.channel() + " · " + n.message() + " · saga " + shortId(n.sagaId()))
                                .toList()));
    }

    /**
     * Clears the saga log and every participant database. The endpoint refuses
     * to reset while a saga is still running, mirroring the sibling demos.
     */
    public void reset() {
        boolean running = store.all().stream()
                .anyMatch(saga -> saga.status() == SagaStatus.RUNNING);
        if (running) {
            throw new IllegalStateException("Cannot reset while a saga is still running");
        }
        store.clear();
        flights.clear();
        hotels.clear();
        cars.clear();
        payments.clear();
        ticketing.clear();
        notifications.clear();
    }

    private static String verdict(Scenario scenario, SagaView orchestration, SagaView choreography) {
        if (!orchestration.status().equals(choreography.status())) {
            return "Divergence: orchestration ended " + orchestration.status()
                    + " while choreography ended " + choreography.status() + ".";
        }

        int compensations = compensations(orchestration) + compensations(choreography);
        int retries = retries(orchestration) + retries(choreography);
        String mechanics = "Both modes ended " + orchestration.status() + "."
                + (compensations > 0 ? " " + compensations + " compensation(s) ran across the two runs." : "")
                + (retries > 0 ? " " + retries + " retry event(s) were recorded." : "");
        return mechanics + " " + scenario.expectedOutcome() + ".";
    }

    private static int compensations(SagaView view) {
        return (int) view.steps().stream()
                .filter(step -> StepStatus.COMPENSATED.name().equals(step.status()))
                .count();
    }

    private static int retries(SagaView view) {
        return (int) view.events().stream()
                .filter(event -> "STEP_RETRYING".equals(event.type()))
                .count();
    }

    private static String shortId(String sagaId) {
        return sagaId.substring(0, Math.min(8, sagaId.length()));
    }
}
