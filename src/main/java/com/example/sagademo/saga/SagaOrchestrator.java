package com.example.sagademo.saga;

import com.example.sagademo.config.SagaProperties;
import com.example.sagademo.core.SagaInstance;
import com.example.sagademo.core.SagaStep;
import com.example.sagademo.core.SagaStepName;
import com.example.sagademo.core.Scenario;
import com.example.sagademo.core.StepKind;
import com.example.sagademo.core.StepStatus;
import com.example.sagademo.participants.CarService;
import com.example.sagademo.participants.FlightService;
import com.example.sagademo.participants.HotelService;
import com.example.sagademo.participants.NotificationService;
import com.example.sagademo.participants.PaymentService;
import com.example.sagademo.participants.TicketingService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static com.example.sagademo.core.SagaStepName.AUTHORIZE_PAYMENT;
import static com.example.sagademo.core.SagaStepName.CAPTURE_PAYMENT;
import static com.example.sagademo.core.SagaStepName.ISSUE_TICKETS;
import static com.example.sagademo.core.SagaStepName.NOTIFY_CUSTOMER;
import static com.example.sagademo.core.SagaStepName.RESERVE_CAR;
import static com.example.sagademo.core.SagaStepName.RESERVE_FLIGHT;
import static com.example.sagademo.core.SagaStepName.RESERVE_HOTEL;

/**
 * Central controller for the orchestration variant. It issues commands to
 * participants, records every step, and runs compensations in reverse order
 * when a step before the pivot fails.
 */
@Service
public class SagaOrchestrator {

    private final SagaStore store;
    private final FlightService flights;
    private final HotelService hotels;
    private final CarService cars;
    private final PaymentService payments;
    private final TicketingService ticketing;
    private final NotificationService notifications;
    private final SagaProperties properties;
    private final Simulation simulation;

    public SagaOrchestrator(
            SagaStore store,
            FlightService flights,
            HotelService hotels,
            CarService cars,
            PaymentService payments,
            TicketingService ticketing,
            NotificationService notifications,
            SagaProperties properties,
            Simulation simulation) {
        this.store = store;
        this.flights = flights;
        this.hotels = hotels;
        this.cars = cars;
        this.payments = payments;
        this.ticketing = ticketing;
        this.notifications = notifications;
        this.properties = properties;
        this.simulation = simulation;
    }

    public void run(SagaInstance saga) {
        Scenario scenario = saga.scenario();
        boolean pivotPassed = false;
        try {
            execute(saga, RESERVE_FLIGHT,
                    () -> flights.reserve(saga.id(), scenario),
                    r -> "Reserved " + r.reference() + " (" + r.route() + ")");
            execute(saga, RESERVE_HOTEL,
                    () -> hotels.reserve(saga.id(), scenario),
                    r -> "Reserved " + r.reference() + " (" + r.roomType() + ")");
            execute(saga, RESERVE_CAR,
                    () -> cars.reserve(saga.id(), scenario),
                    r -> "Reserved " + r.reference() + " (" + r.vehicle() + ")");
            execute(saga, AUTHORIZE_PAYMENT,
                    () -> payments.authorize(saga.id(), scenario),
                    p -> "Authorized " + p.reference() + " for " + p.amount());
            pivotPassed = true;
            executeWithRetry(saga, CAPTURE_PAYMENT,
                    () -> payments.capture(saga.id(), scenario),
                    p -> "Captured " + p.reference());
            executeWithRetry(saga, ISSUE_TICKETS,
                    () -> ticketing.issue(saga.id(), scenario),
                    t -> "Issued ticket " + t.reference());
            executeWithRetry(saga, NOTIFY_CUSTOMER,
                    () -> notifications.send(saga.id()),
                    n -> n.message());
            store.complete(saga,
                    "Booking confirmed. Payment captured, tickets issued, and the customer was notified.");
        } catch (StepFailedException failure) {
            if (pivotPassed) {
                store.needsAttention(saga,
                        "Payment was authorized at the pivot, but " + failure.step().label()
                                + " could not be completed after " + properties.maxAttempts()
                                + " attempts. The saga must be retried or completed manually; it cannot be compensated.");
            } else {
                compensate(saga, failure);
            }
        }
    }

    private <T> void execute(
            SagaInstance saga,
            SagaStepName name,
            Supplier<T> action,
            Function<T, String> detail) {
        saga.beginStep(name);
        simulation.latency();
        try {
            T result = action.get();
            saga.succeedStep(name, detail.apply(result));
        } catch (RuntimeException e) {
            String message = message(e);
            saga.failStep(name, message);
            throw new StepFailedException(name, message);
        }
    }

    private <T> void executeWithRetry(
            SagaInstance saga,
            SagaStepName name,
            Supplier<T> action,
            Function<T, String> detail) {
        int maxAttempts = properties.maxAttempts();
        RuntimeException last = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (attempt == 1) {
                saga.beginStep(name);
            } else {
                saga.retryingStep(name, attempt, message(last));
            }
            simulation.latency();
            try {
                T result = action.get();
                saga.succeedStep(name, detail.apply(result));
                return;
            } catch (RuntimeException e) {
                last = e;
                if (attempt < maxAttempts) {
                    simulation.backoff(attempt);
                }
            }
        }
        String failureDetail = "Gave up after " + maxAttempts + " attempts: " + message(last);
        saga.failStep(name, failureDetail);
        throw new StepFailedException(name, failureDetail);
    }

    private void compensate(SagaInstance saga, StepFailedException failure) {
        saga.skipPending();

        List<SagaStep> reversed = new ArrayList<>(saga.steps());
        Collections.reverse(reversed);

        List<SagaStepName> failedCompensations = new ArrayList<>();
        int compensated = 0;

        for (SagaStep step : reversed) {
            if (step.kind() != StepKind.COMPENSABLE || step.status() != StepStatus.SUCCEEDED) {
                continue;
            }
            SagaStepName name = step.name();
            saga.beginCompensation(name);
            simulation.latency();
            try {
                boolean released = switch (name) {
                    case RESERVE_FLIGHT -> flights.release(saga.id());
                    case RESERVE_HOTEL -> hotels.cancel(saga.id(), saga.scenario());
                    case RESERVE_CAR -> cars.cancel(saga.id());
                    default -> throw new IllegalStateException("Step is not compensable: " + name);
                };
                if (released) {
                    saga.compensated(name, compensationDetail(name));
                    compensated++;
                } else {
                    saga.compensationFailed(name,
                            "Compensation had no effect for " + name.label().toLowerCase());
                    failedCompensations.add(name);
                }
            } catch (RuntimeException e) {
                saga.compensationFailed(name, message(e));
                failedCompensations.add(name);
            }
        }

        String failedLabel = failure.step().label();
        if (!failedCompensations.isEmpty()) {
            store.compensationFailed(saga,
                    "Booking failed at " + failedLabel + ". Compensation failed for "
                            + labels(failedCompensations)
                            + "; manual intervention is required.");
        } else if (compensated == 0) {
            store.failed(saga,
                    "Booking failed at " + failedLabel + ". No compensable work had completed.");
        } else {
            store.compensated(saga,
                    "Booking failed at " + failedLabel + ". "
                            + compensated + " compensable step(s) were rolled back.");
        }
    }

    private static String compensationDetail(SagaStepName name) {
        return switch (name) {
            case RESERVE_FLIGHT -> "Released the flight reservation";
            case RESERVE_HOTEL -> "Cancelled the hotel reservation";
            case RESERVE_CAR -> "Cancelled the car reservation";
            default -> "Compensated";
        };
    }

    private static String labels(List<SagaStepName> steps) {
        return steps.stream()
                .map(SagaStepName::label)
                .collect(Collectors.joining(", "));
    }

    private static String message(Throwable error) {
        if (error == null) {
            return "unknown error";
        }
        String message = error.getMessage();
        return message == null || message.isBlank()
                ? error.getClass().getSimpleName()
                : message;
    }

    private static final class StepFailedException extends RuntimeException {

        private final SagaStepName step;

        private StepFailedException(SagaStepName step, String message) {
            super(message);
            this.step = step;
        }

        private SagaStepName step() {
            return step;
        }
    }
}
