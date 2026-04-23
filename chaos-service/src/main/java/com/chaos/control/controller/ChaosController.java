package com.chaos.control.controller;

import com.chaos.control.cdc.CdcMetricsAggregator;
import com.chaos.control.model.ChaosCommand;
import com.chaos.control.service.BacklogSimulator;
import com.chaos.control.service.ChaosOrchestrator;
import com.chaos.events.FailureInjectedEvent;
import com.chaos.events.Topics;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/chaos")
@Tag(name = "Chaos Control Plane", description = "Central chaos engineering control API")
public class ChaosController {

    private final ChaosOrchestrator orchestrator;
    private final CdcMetricsAggregator cdcMetrics;
    private final BacklogSimulator backlog;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public ChaosController(ChaosOrchestrator orchestrator,
                           CdcMetricsAggregator cdcMetrics,
                           BacklogSimulator backlog,
                           KafkaTemplate<String, Object> kafkaTemplate) {
        this.orchestrator = orchestrator;
        this.cdcMetrics = cdcMetrics;
        this.backlog = backlog;
        this.kafkaTemplate = kafkaTemplate;
    }

    @GetMapping("/status")
    @Operation(summary = "Get chaos status of all services")
    public ResponseEntity<List<Map<String, Object>>> status() {
        return ResponseEntity.ok(orchestrator.getStatus());
    }

    @PostMapping("/inject")
    @Operation(summary = "Inject chaos into one or all services",
               description = "service: user-service | order-service | all\ntype: latency | failure | service-down | reset")
    public ResponseEntity<List<Map<String, Object>>> inject(@RequestBody ChaosCommand command) {
        return ResponseEntity.ok(orchestrator.applyCommand(command));
    }

    @PostMapping("/reset-all")
    @Operation(summary = "Reset all chaos settings across all services")
    public ResponseEntity<List<Map<String, Object>>> resetAll() {
        ChaosCommand reset = new ChaosCommand("all", "reset", false, 0, 0);
        return ResponseEntity.ok(orchestrator.applyCommand(reset));
    }

    @GetMapping("/audit")
    @Operation(summary = "Get chaos command audit log")
    public ResponseEntity<List<Object>> audit() {
        return ResponseEntity.ok(orchestrator.getAuditLog());
    }

    @GetMapping("/rules")
    @Operation(summary = "List active chaos rules from Redis (with TTL)")
    public ResponseEntity<List<Map<String, Object>>> rules() {
        return ResponseEntity.ok(orchestrator.getStatus());
    }

    @GetMapping("/cdc/stats")
    @Operation(summary = "Aggregated Debezium CDC counts per table and op")
    public ResponseEntity<Map<String, Object>> cdcStats() {
        return ResponseEntity.ok(cdcMetrics.snapshot());
    }

    @PostMapping("/publish")
    @Operation(summary = "Publish a FailureInjectedEvent directly to chaos.events (bypasses Redis rule-store)",
               description = "Useful for exercising consumers without mutating Redis state.")
    public ResponseEntity<Map<String, Object>> publish(@RequestBody ChaosCommand command) {
        FailureInjectedEvent event = FailureInjectedEvent.of(
                command.service(), command.type(), command.enabled(),
                command.latencyMs(), command.failureRate(),
                command.ttlSeconds(), "chaos-service");
        kafkaTemplate.send(Topics.CHAOS_EVENTS, command.service(), event);
        return ResponseEntity.ok(Map.of(
                "status", "PUBLISHED",
                "topic", Topics.CHAOS_EVENTS,
                "eventId", event.eventId()));
    }

    @PostMapping("/backlog/start")
    @Operation(summary = "Start a synthetic backlog producer on orders.events",
               description = "total: how many events to publish (1..100000); ratePerSecond: 1..5000")
    public ResponseEntity<Map<String, Object>> backlogStart(
            @RequestParam(defaultValue = "1000") int total,
            @RequestParam(defaultValue = "100") int ratePerSecond) {
        return ResponseEntity.ok(backlog.start(total, ratePerSecond));
    }

    @GetMapping("/backlog/status")
    @Operation(summary = "Current backlog simulator status")
    public ResponseEntity<Map<String, Object>> backlogStatus() {
        return ResponseEntity.ok(backlog.status());
    }

    @PostMapping("/backlog/stop")
    @Operation(summary = "Stop the running backlog simulator")
    public ResponseEntity<Map<String, Object>> backlogStop() {
        return ResponseEntity.ok(backlog.stop());
    }
}
