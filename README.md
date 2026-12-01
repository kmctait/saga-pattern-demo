# Saga Pattern Demo (Java / Spring Boot)

A self-contained Java demo that shows the
[Azure Architecture Center: Saga design pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/saga)
using a travel-booking workflow. The same scenario can be executed two ways:

1. **Orchestration** — a central `SagaOrchestrator` issues commands, records each step,
   and runs compensations in reverse order.
2. **Choreography** — participants exchange domain events through an in-process bus.
   There is no central controller; a tracker folds the events into the same saga view.

Both implementations update identical step and event projections, so the dashboard can compare
them side by side. The project uses **Spring Boot 3.2** and **Java 21**, with no external broker or
database, so the whole demo runs as one process.

---

## The pattern in one minute

A saga replaces one distributed transaction with a sequence of local transactions:

| Kind | Meaning in this demo |
|---|---|
| **Compensable** | Can be undone before the pivot: reserve flight, hotel, and car |
| **Pivot** | Point of no return: authorize the payment |
| **Retryable** | Must complete after the pivot: capture payment, issue tickets, notify customer |

If a compensable step fails, the completed compensable steps are undone with **compensating
transactions** in reverse order. If the pivot has already succeeded, the saga must not compensate;
it retries idempotent steps and needs attention if they exhaust their attempts. Compensations can
also fail, which leaves the system inconsistent and requires manual repair. Those cases are
deliberately included as scenarios.

---

## Architecture

```mermaid
flowchart LR
    UI["Dashboard<br/>http://localhost:8093"] --> API["REST API<br/>/api/*"]

    subgraph APP["saga-pattern-demo :8093"]
        direction TB
        API --> ORCH["SagaOrchestrator<br/>central commands"]
        API --> CHOR["ChoreographySaga<br/>BOOKING_REQUESTED"]

        CHOR --> BUS["BookingEventBus<br/>ordered in-process queue"]
        BUS --> FLIGHT["Flight participant"]
        BUS --> HOTEL["Hotel participant"]
        BUS --> CAR["Car participant"]
        BUS --> PAY["Payment participant<br/>pivot + retries"]
        BUS --> TIX["Ticketing participant<br/>retries"]
        BUS --> NOTIFY["Notification participant"]

        FLIGHT --> TRACKER["SagaTracker<br/>monitoring projection"]
        HOTEL --> TRACKER
        CAR --> TRACKER
        PAY --> TRACKER
        TIX --> TRACKER
        NOTIFY --> TRACKER

        ORCH --> SERVICES["Flight, hotel, car,<br/>payment, ticketing, notification"]
        FLIGHT --> SERVICES
        HOTEL --> SERVICES
        CAR --> SERVICES
        PAY --> SERVICES
        TIX --> SERVICES
        NOTIFY --> SERVICES

        ORCH --> STORE["SagaStore<br/>saga log"]
        TRACKER --> STORE
        SERVICES --> DATA[("Per-service<br/>in-memory data")]
    end
```

In a real system each participant would own a separate database and communicate through a broker.
This demo keeps that separation in code while running everything in one JVM.

---

## Saga steps

| # | Step | Kind | Participant | Compensation |
|---|---|---|---|---|
| 1 | Reserve flight | Compensable | Flight service | Release reservation |
| 2 | Reserve hotel | Compensable | Hotel service | Cancel reservation |
| 3 | Reserve car | Compensable | Car service | Cancel reservation |
| 4 | Authorize payment | **Pivot** | Payment service | Not compensated after success |
| 5 | Capture payment | Retryable | Payment service | None; idempotent retry |
| 6 | Issue tickets | Retryable | Ticketing service | None; idempotent retry |
| 7 | Notify customer | Retryable | Notification service | None |

---

## Scenarios

The demo injects failures at each important point in the flow.

| Scenario | What fails | Final state |
|---|---|---|
| `HAPPY_PATH` | Nothing | `COMPLETED` |
| `FLIGHT_UNAVAILABLE` | First compensable step | `FAILED`, nothing to undo |
| `HOTEL_SOLD_OUT` | Hotel, after flight | `COMPENSATED`, flight released |
| `CAR_UNAVAILABLE` | Car, after flight and hotel | `COMPENSATED`, hotel and flight released |
| `PAYMENT_DECLINED` | Pivot authorization | `COMPENSATED`, all three reservations released |
| `FLAKY_TICKETING` | Ticketing fails twice, then succeeds | `COMPLETED` after two retries |
| `CAPTURE_FLAKY` | Capture times out once, then succeeds | `COMPLETED` after one retry |
| `COMPENSATION_FAILURE` | Payment declined and hotel cancellation fails | `COMPENSATION_FAILED`, manual intervention |
| `TICKETING_OUTAGE` | Ticketing never succeeds after the pivot | `NEEDS_ATTENTION`, no compensation allowed |

`COMPENSATION_FAILURE` and `TICKETING_OUTAGE` are the important edge cases from the article:
a compensating transaction is best-effort, and once the pivot has passed the saga cannot undo its
way back to the starting state.

---

## Quick start

Requirements: **JDK 21** and **curl** (used by the script for its health check). The Gradle wrapper
is included, so no local Gradle installation is needed.

```bash
cd saga-pattern-demo
./run-demo.sh
```

The script builds the jar, starts it on port **8093**, waits for `/actuator/health`, and prints the
dashboard URL. Open:

**http://localhost:8093**

Press `Ctrl+C` to stop. Logs go to `logs/app.log`.

### Manual start

```bash
./gradlew build
java -jar build/libs/saga-pattern-demo.jar
```

To make the demo finish instantly:

```bash
java -jar build/libs/saga-pattern-demo.jar \
  --saga.step-latency-ms=0 --saga.retry-backoff-ms=0
```

---

## What to try

- **Compare both modes** for `PAYMENT_DECLINED`. Both end `COMPENSATED`, but the orchestration
  card shows a central command sequence while the choreography card shows the event chain.
- **Compare `COMPENSATION_FAILURE`**. The hotel reservation is still held after the saga ends;
  the status is `COMPENSATION_FAILED`, not `COMPENSATED`.
- **Compare `TICKETING_OUTAGE`**. The pivot succeeded, so the saga retries and ends
  `NEEDS_ATTENTION`. No compensation is attempted.
- **Run all 9 scenarios** to see the full matrix in one table.
- Watch **Participant data** after a compensation: released reservations disappear, while the
  failed hotel cancellation remains.

### curl examples

```bash
# List scenarios
curl -s http://localhost:8093/api/scenarios | python3 -m json.tool

# Run both implementations for one scenario
curl -s -X POST 'http://localhost:8093/api/scenarios/compare?scenario=PAYMENT_DECLINED' \
  | python3 -m json.tool

# Run only the choreographed version
curl -s -X POST 'http://localhost:8093/api/sagas?mode=CHOREOGRAPHY&scenario=HOTEL_SOLD_OUT' \
  | python3 -c "import json,sys; d=json.load(sys.stdin); print(d['status'], d['outcome'])"

# Run every scenario through both modes
curl -s -X POST http://localhost:8093/api/scenarios/all | python3 -m json.tool

# Metrics, participant data, and recent sagas
curl -s http://localhost:8093/api/metrics | python3 -m json.tool
curl -s http://localhost:8093/api/participants | python3 -m json.tool
curl -s 'http://localhost:8093/api/sagas?limit=10' | python3 -m json.tool

# Clear the saga log and every simulated participant database
curl -s -X POST http://localhost:8093/api/admin/reset
```

A ready-to-run IntelliJ HTTP Client file is included at [`requests.http`](requests.http).

---

## API

| Endpoint | Description |
|---|---|
| `GET /` | Interactive dashboard |
| `GET /api/scenarios` | Scenario catalogue with descriptions and expected outcomes |
| `POST /api/sagas?mode=&scenario=` | Run one saga synchronously and return its view |
| `GET /api/sagas?limit=20` | Recent sagas, newest first |
| `GET /api/sagas/{id}` | One saga, or `404` |
| `POST /api/scenarios/compare?scenario=` | Run the same scenario in both modes and compare |
| `POST /api/scenarios/all` | Run all nine scenarios in both modes |
| `GET /api/metrics` | Totals by status/mode, compensations, retries |
| `GET /api/participants` | Active records in each simulated service |
| `POST /api/admin/reset` | Clear the saga log and participant data; `409` if a saga is running |

`mode` is `ORCHESTRATION` (default) or `CHOREOGRAPHY`. `scenario` is one of the IDs in the table
above.

### Saga view

```json
{
  "id": "…",
  "mode": "ORCHESTRATION",
  "scenario": "PAYMENT_DECLINED",
  "scenarioLabel": "Payment declined",
  "status": "COMPENSATED",
  "success": false,
  "needsAttention": false,
  "outcome": "Booking failed at Authorize payment. 3 compensable step(s) were rolled back.",
  "durationMs": 412,
  "steps": [
    {
      "name": "RESERVE_FLIGHT",
      "label": "Reserve flight",
      "kind": "COMPENSABLE",
      "status": "COMPENSATED",
      "attempts": 1,
      "detail": "Released the flight reservation",
      "durationMs": 45
    }
  ],
  "events": [
    { "sequence": 1, "type": "SAGA_STARTED", "message": "ORCHESTRATION saga started…" }
  ]
}
```

Statuses are `RUNNING`, `COMPLETED`, `COMPENSATED`, `FAILED`, `COMPENSATION_FAILED`, and
`NEEDS_ATTENTION`. Step statuses add `PENDING`, `RETRYING`, `COMPENSATING`, and `SKIPPED`.

---

## How the implementations work

### Orchestration

[`SagaOrchestrator`](src/main/java/com/example/sagademo/saga/SagaOrchestrator.java) calls the
participants in order. Each command is wrapped in `execute` or `executeWithRetry`, which records
the step and emits timeline events.

- Before the pivot, a failure throws `StepFailedException`; `compensate` walks the completed
  compensable steps in reverse order.
- After the pivot, retryable steps use `saga.max-attempts` with linear backoff. If they exhaust
  their attempts, the saga ends `NEEDS_ATTENTION` and is not compensated.
- If a compensation itself fails, the remaining compensations are still attempted, but the saga
  ends `COMPENSATION_FAILED`.

### Choreography

[`ChoreographySaga`](src/main/java/com/example/sagademo/saga/ChoreographySaga.java) publishes only
`BOOKING_REQUESTED`. Each participant listens for the event it cares about and publishes the next
domain event:

```
BOOKING_REQUESTED → FLIGHT_RESERVED → HOTEL_RESERVED → CAR_RESERVED
→ PAYMENT_AUTHORIZED → PAYMENT_CAPTURED → TICKET_ISSUED → CUSTOMER_NOTIFIED
```

A pre-pivot failure publishes `BOOKING_FAILED`, and the compensation chain runs in reverse:
car → hotel → flight. A post-pivot failure publishes `RETRY_EXHAUSTED` instead.

[`SagaTracker`](src/main/java/com/example/sagademo/saga/choreography/SagaTracker.java) is a
monitoring projection. It listens to the same events and updates the shared saga view without
issuing any commands.

[`BookingEventBus`](src/main/java/com/example/sagademo/saga/choreography/BookingEventBus.java)
exists because Spring's synchronous event multicaster dispatches nested events re-entrantly, which
can reorder a choreography. The bus queues events and drains them one at a time, similar to an
ordered broker delivery. This keeps the demo deterministic when participants publish from inside
event listeners.

### Idempotence and compensation

The participant services use the saga id as an idempotency key:

- Reserving a flight, hotel, car, or ticket for the same saga id returns the existing record.
- Authorizing an already-authorized payment returns the existing payment.
- Capturing an already-captured payment returns the existing capture.
- Cancelling removes the record; a missing record is reported as "nothing to cancel" rather than
  treated as an error.

This is what makes retries after a timeout safe. It is also why the choreography can confirm a
release even when no reservation exists.

---

## Orchestration vs choreography

| Concern | Orchestration | Choreography |
|---|---|---|
| Control flow | Central orchestrator | Participants react to events |
| Coupling | Participants know only commands | Participants subscribe to each other's events |
| Visibility | Orchestrator owns the state machine | Tracker reconstructs state from events |
| Single point of failure | Orchestrator | No central controller, but event flow is implicit |
| Adding a step | Change the orchestrator | Add a participant and its subscriptions |
| Cyclic dependency risk | Low | Higher as the workflow grows |
| Best fit | Complex workflows with many steps | Simple workflows with few participants |

The demo intentionally keeps both implementations in one codebase so the difference is visible
rather than theoretical.

---

## Metrics

`GET /api/metrics` reports:

- total sagas and counts by status and mode;
- completed, compensated, failed, compensation-failed, and needs-attention totals;
- total compensated steps;
- total retry events.

The dashboard polls metrics, participant data, and recent sagas every ten seconds. Existing run
results remain on screen while the background data refreshes.

---

## Configuration

Defaults live in [`src/main/resources/application.yml`](src/main/resources/application.yml):

| Property | Default | Meaning |
|---|---|---|
| `server.port` | `8093` | HTTP port |
| `saga.step-latency-ms` | `45` | Simulated latency for each local transaction |
| `saga.max-attempts` | `3` | Attempts for retryable steps after the pivot |
| `saga.retry-backoff-ms` | `60` | Linear backoff between attempts |

Tests override the latency and backoff to zero in
[`src/test/resources/application.yml`](src/test/resources/application.yml).

---

## Tests

```bash
./gradlew test
```

Included tests:

- `SagaScenarioTest` — every scenario in both modes, expected status, compensation count, retry
  count, pivot behaviour, retry limit, participant data, and reset.
- `SagaControllerTest` — scenario catalogue, compare endpoint, single run and read-back, metrics,
  participants, invalid mode, `404`, and reset.

The tests use the real Spring context with simulated latency set to zero.

---

## Project structure

```
saga-pattern-demo/
├── build.gradle
├── settings.gradle
├── gradlew, gradlew.bat
├── run-demo.sh                     # build + start on :8093 + health check
├── requests.http                   # IntelliJ HTTP Client examples
└── src/
    ├── main/
    │   ├── java/com/example/sagademo/
    │   │   ├── SagaDemoApplication.java
    │   │   ├── config/             # configuration properties
    │   │   ├── core/               # saga state, steps, events, scenarios
    │   │   ├── model/              # API view models
    │   │   ├── participants/       # simulated local services
    │   │   ├── saga/               # orchestrator, store, choreography entry point
    │   │   │   └── choreography/   # participants, event bus, tracker
    │   │   ├── service/            # run/compare/metrics/reset application service
    │   │   └── web/                # REST controller and error handling
    │   └── resources/
    │       ├── application.yml
    │       └── static/index.html   # dashboard
    └── test/java/com/example/sagademo/
```

---

## Mapping to the Microsoft article

| Article guidance | Where it appears in this demo |
|---|---|
| Replace a distributed transaction with local transactions | Six simulated services, each owning its own in-memory data |
| Compensable transactions can be undone | Flight, hotel, and car reservations with release/cancel |
| Pivot is the point of no return | `AUTHORIZE_PAYMENT` |
| Retryable transactions are idempotent | Capture, ticketing, notification; participants use the saga id as an idempotency key |
| Choreography uses events without a controller | `ChoreographySaga` and the participant event chain |
| Orchestration uses a central controller | `SagaOrchestrator` |
| Compensations may fail | `COMPENSATION_FAILURE` leaves the hotel reservation held |
| Monitor and track sagas | `SagaTracker`, the saga log, metrics, and dashboard timeline |
| Handle transient failures and idempotence | Configurable retries plus idempotent participant operations |
| Data anomalies need strategies | Documented below; the demo avoids cross-saga concurrent writes |

---

## Production caveats

This project is intentionally in-memory and single-instance so it is easy to run and read. Before
using these ideas for real:

- **Persist the saga log.** Store saga state and outbound commands atomically with a transactional
  outbox so a crash cannot lose a step.
- **Use a real broker.** Kafka, Azure Service Bus, or another durable queue provides ordering,
  partitioning by saga id, and at-least-once delivery. The in-process bus is only a demo.
- **Make every participant idempotent.** At-least-once delivery means duplicates. Use a unique
  business key or an idempotent consumer table.
- **Define timeouts and retry budgets.** Retries after the pivot need bounded attempts and
  backoff. Avoid retry storms and alert when a saga lands in `NEEDS_ATTENTION`.
- **Compensations are best-effort.** Design manual repair paths for `COMPENSATION_FAILED`, and
  make compensation operations themselves idempotent.
- **Consider isolation anomalies.** Multiple sagas can read partially completed work. Use semantic
  locks, commutative updates, rereads, or version checks where the business risk justifies it.
- **Monitor the workflow, not just the services.** Track stuck sagas, retry counts, compensation
  failures, and time spent in each step. Expose a dashboard or feed these signals into your
  observability platform.
- **Keep the orchestrator highly available.** In orchestration, the orchestrator owns the state
  machine; scale it with durable state rather than process memory.
