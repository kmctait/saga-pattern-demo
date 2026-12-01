package com.example.sagademo;

import com.example.sagademo.core.SagaMode;
import com.example.sagademo.core.SagaStatus;
import com.example.sagademo.core.Scenario;
import com.example.sagademo.core.StepStatus;
import com.example.sagademo.model.ComparisonResult;
import com.example.sagademo.model.SagaView;
import com.example.sagademo.service.SagaDemoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class SagaScenarioTest {

    private static final Map<Scenario, SagaStatus> EXPECTED_STATUS = Map.ofEntries(
            Map.entry(Scenario.HAPPY_PATH, SagaStatus.COMPLETED),
            Map.entry(Scenario.FLIGHT_UNAVAILABLE, SagaStatus.FAILED),
            Map.entry(Scenario.HOTEL_SOLD_OUT, SagaStatus.COMPENSATED),
            Map.entry(Scenario.CAR_UNAVAILABLE, SagaStatus.COMPENSATED),
            Map.entry(Scenario.PAYMENT_DECLINED, SagaStatus.COMPENSATED),
            Map.entry(Scenario.FLAKY_TICKETING, SagaStatus.COMPLETED),
            Map.entry(Scenario.CAPTURE_FLAKY, SagaStatus.COMPLETED),
            Map.entry(Scenario.COMPENSATION_FAILURE, SagaStatus.COMPENSATION_FAILED),
            Map.entry(Scenario.TICKETING_OUTAGE, SagaStatus.NEEDS_ATTENTION));

    private static final Map<Scenario, Integer> EXPECTED_COMPENSATIONS = Map.ofEntries(
            Map.entry(Scenario.HAPPY_PATH, 0),
            Map.entry(Scenario.FLIGHT_UNAVAILABLE, 0),
            Map.entry(Scenario.HOTEL_SOLD_OUT, 1),
            Map.entry(Scenario.CAR_UNAVAILABLE, 2),
            Map.entry(Scenario.PAYMENT_DECLINED, 3),
            Map.entry(Scenario.FLAKY_TICKETING, 0),
            Map.entry(Scenario.CAPTURE_FLAKY, 0),
            Map.entry(Scenario.COMPENSATION_FAILURE, 2),
            Map.entry(Scenario.TICKETING_OUTAGE, 0));

    private static final Map<Scenario, Integer> EXPECTED_RETRIES = Map.ofEntries(
            Map.entry(Scenario.HAPPY_PATH, 0),
            Map.entry(Scenario.FLIGHT_UNAVAILABLE, 0),
            Map.entry(Scenario.HOTEL_SOLD_OUT, 0),
            Map.entry(Scenario.CAR_UNAVAILABLE, 0),
            Map.entry(Scenario.PAYMENT_DECLINED, 0),
            Map.entry(Scenario.FLAKY_TICKETING, 2),
            Map.entry(Scenario.CAPTURE_FLAKY, 1),
            Map.entry(Scenario.COMPENSATION_FAILURE, 0),
            Map.entry(Scenario.TICKETING_OUTAGE, 2));

    @Autowired
    private SagaDemoService demo;

    @BeforeEach
    void reset() {
        demo.reset();
    }

    @ParameterizedTest
    @EnumSource(Scenario.class)
    void orchestrationProducesTheExpectedOutcome(Scenario scenario) {
        SagaView view = demo.run(SagaMode.ORCHESTRATION, scenario);

        assertThat(view.status()).isEqualTo(EXPECTED_STATUS.get(scenario).name());
        assertThat(compensations(view)).isEqualTo(EXPECTED_COMPENSATIONS.get(scenario));
        assertThat(retries(view)).isEqualTo(EXPECTED_RETRIES.get(scenario));
        assertThat(view.outcome()).isNotBlank();
    }

    @ParameterizedTest
    @EnumSource(Scenario.class)
    void choreographyProducesTheExpectedOutcome(Scenario scenario) {
        SagaView view = demo.run(SagaMode.CHOREOGRAPHY, scenario);

        assertThat(view.status()).isEqualTo(EXPECTED_STATUS.get(scenario).name());
        assertThat(compensations(view)).isEqualTo(EXPECTED_COMPENSATIONS.get(scenario));
        assertThat(retries(view)).isEqualTo(EXPECTED_RETRIES.get(scenario));
        assertThat(view.outcome()).isNotBlank();
    }

    @ParameterizedTest
    @EnumSource(Scenario.class)
    void bothModesReachTheSameBusinessOutcome(Scenario scenario) {
        ComparisonResult result = demo.compare(scenario);

        assertThat(result.orchestration().status())
                .isEqualTo(EXPECTED_STATUS.get(scenario).name());
        assertThat(result.choreography().status())
                .isEqualTo(EXPECTED_STATUS.get(scenario).name());
        assertThat(result.verdict()).contains("Both modes ended");
        assertThat(result.scenario()).isEqualTo(scenario.name());
    }

    @Test
    void pivotFailureIsCompensatedWhilePostPivotFailureIsNot() {
        SagaView declined = demo.run(SagaMode.ORCHESTRATION, Scenario.PAYMENT_DECLINED);
        assertThat(declined.steps())
                .filteredOn(step -> step.status().equals(StepStatus.COMPENSATED.name()))
                .extracting(step -> step.name())
                .containsExactlyInAnyOrder("RESERVE_FLIGHT", "RESERVE_HOTEL", "RESERVE_CAR");

        SagaView outage = demo.run(SagaMode.ORCHESTRATION, Scenario.TICKETING_OUTAGE);
        assertThat(outage.steps())
                .filteredOn(step -> step.status().equals(StepStatus.COMPENSATED.name()))
                .isEmpty();
        assertThat(outage.needsAttention()).isTrue();
    }

    @Test
    void simulationRunsAtConfiguredRetryLimit() {
        SagaView view = demo.run(SagaMode.ORCHESTRATION, Scenario.TICKETING_OUTAGE);

        assertThat(view.steps())
                .filteredOn(step -> step.name().equals("ISSUE_TICKETS"))
                .singleElement()
                .satisfies(step -> {
                    assertThat(step.status()).isEqualTo(StepStatus.FAILED.name());
                    assertThat(step.attempts()).isEqualTo(3);
                });
    }

    @Test
    void participantDataReflectsCommitAndCompensation() {
        demo.run(SagaMode.ORCHESTRATION, Scenario.HAPPY_PATH);
        assertThat(demo.participants())
                .allSatisfy(snapshot -> assertThat(snapshot.activeRecords()).isEqualTo(1));

        demo.reset();
        demo.run(SagaMode.ORCHESTRATION, Scenario.COMPENSATION_FAILURE);
        assertThat(demo.participants())
                .filteredOn(snapshot -> snapshot.service().equals("Hotel"))
                .singleElement()
                .satisfies(snapshot -> assertThat(snapshot.activeRecords()).isEqualTo(1));
        assertThat(demo.participants())
                .filteredOn(snapshot -> snapshot.service().equals("Flight"))
                .singleElement()
                .satisfies(snapshot -> assertThat(snapshot.activeRecords()).isZero());
    }

    @Test
    void resetClearsSagaLogAndParticipantState() {
        demo.compare(Scenario.PAYMENT_DECLINED);
        assertThat(demo.metrics().totalSagas()).isEqualTo(2);

        demo.reset();

        assertThat(demo.metrics().totalSagas()).isZero();
        assertThat(demo.participants())
                .allSatisfy(snapshot -> assertThat(snapshot.activeRecords()).isZero());
    }

    private static int compensations(SagaView view) {
        return (int) view.steps().stream()
                .filter(step -> step.status().equals(StepStatus.COMPENSATED.name()))
                .count();
    }

    private static int retries(SagaView view) {
        return (int) view.events().stream()
                .filter(event -> event.type().equals("STEP_RETRYING"))
                .count();
    }
}
