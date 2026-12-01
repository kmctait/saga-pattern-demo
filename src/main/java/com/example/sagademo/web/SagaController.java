package com.example.sagademo.web;

import com.example.sagademo.core.SagaMode;
import com.example.sagademo.core.Scenario;
import com.example.sagademo.model.ComparisonResult;
import com.example.sagademo.model.MetricsSnapshot;
import com.example.sagademo.model.ParticipantSnapshot;
import com.example.sagademo.model.SagaView;
import com.example.sagademo.model.ScenarioInfo;
import com.example.sagademo.service.SagaDemoService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class SagaController {

    private final SagaDemoService demo;

    public SagaController(SagaDemoService demo) {
        this.demo = demo;
    }

    @GetMapping("/scenarios")
    public List<ScenarioInfo> scenarios() {
        return Arrays.stream(Scenario.values())
                .map(ScenarioInfo::from)
                .toList();
    }

    /**
     * Runs a single saga synchronously. Example:
     * {@code POST /api/sagas?mode=ORCHESTRATION&scenario=HOTEL_SOLD_OUT}
     */
    @PostMapping("/sagas")
    public SagaView run(
            @RequestParam(defaultValue = "ORCHESTRATION") SagaMode mode,
            @RequestParam(defaultValue = "HAPPY_PATH") Scenario scenario) {
        return demo.run(mode, scenario);
    }

    @GetMapping("/sagas")
    public List<SagaView> recent(@RequestParam(defaultValue = "20") int limit) {
        return demo.recent(limit);
    }

    @GetMapping("/sagas/{id}")
    public ResponseEntity<SagaView> saga(@PathVariable String id) {
        try {
            return ResponseEntity.ok(demo.view(id));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }

    /**
     * Runs one scenario through orchestration and choreography and compares
     * the two projections.
     */
    @PostMapping("/scenarios/compare")
    public ComparisonResult compare(
            @RequestParam(defaultValue = "HAPPY_PATH") Scenario scenario) {
        return demo.compare(scenario);
    }

    /**
     * Runs every failure scenario through both implementations. Handy for a
     * one-click tour of the whole demo; it takes a few seconds by default.
     */
    @PostMapping("/scenarios/all")
    public List<ComparisonResult> compareAll() {
        return demo.compareAll();
    }

    @GetMapping("/metrics")
    public MetricsSnapshot metrics() {
        return demo.metrics();
    }

    @GetMapping("/participants")
    public List<ParticipantSnapshot> participants() {
        return demo.participants();
    }

    @PostMapping("/admin/reset")
    public ResponseEntity<Map<String, Object>> reset() {
        try {
            demo.reset();
            return ResponseEntity.ok(Map.of("reset", true));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", e.getMessage()));
        }
    }
}
