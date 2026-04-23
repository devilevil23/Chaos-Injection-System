package com.chaos.control.service;

import com.chaos.control.model.ChaosCommand;
import com.chaos.events.FailureInjectedEvent;
import com.chaos.events.Topics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Event-driven orchestrator:
 *   1. Writes rule to Redis (source of truth, TTL-governed).
 *   2. Publishes FailureInjectedEvent to chaos.events (fan-out notification).
 * Services react by listening to chaos.events and/or reading Redis.
 */
@Service
public class ChaosOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(ChaosOrchestrator.class);

    private static final List<String> KNOWN_SERVICES = List.of("user-service", "order-service");

    private final ChaosRuleStore ruleStore;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final Counter chaosCommandCounter;

    public ChaosOrchestrator(ChaosRuleStore ruleStore,
                             KafkaTemplate<String, Object> kafkaTemplate,
                             MeterRegistry registry) {
        this.ruleStore = ruleStore;
        this.kafkaTemplate = kafkaTemplate;
        this.chaosCommandCounter = Counter.builder("chaos.commands.total")
            .description("Total chaos commands issued")
            .register(registry);
    }

    public List<Map<String, Object>> applyCommand(ChaosCommand cmd) {
        List<String> targets = resolveTargets(cmd.service());
        List<Map<String, Object>> results = new ArrayList<>();

        for (String svc : targets) {
            try {
                ruleStore.upsert(svc, cmd);
                FailureInjectedEvent event = FailureInjectedEvent.of(
                        svc, cmd.type(), cmd.enabled(),
                        cmd.latencyMs(), cmd.failureRate(),
                        cmd.ttlSeconds(), "chaos-service");
                kafkaTemplate.send(Topics.CHAOS_EVENTS, svc, event);
                chaosCommandCounter.increment();
                results.add(Map.of(
                    "service", svc,
                    "status", "OK",
                    "command", cmd.type(),
                    "ttlSeconds", cmd.ttlSeconds(),
                    "eventId", event.eventId()));
                log.info("[CHAOS-ORCHESTRATOR] Applied {}={} to {} (ttl={}s)",
                        cmd.type(), cmd.enabled(), svc, cmd.ttlSeconds());
            } catch (Exception e) {
                log.error("[CHAOS-ORCHESTRATOR] Failed to apply {} to {}: {}",
                        cmd.type(), svc, e.getMessage());
                results.add(Map.of("service", svc, "status", "ERROR", "error", e.getMessage()));
            }
        }

        ruleStore.appendAudit(Map.of(
            "timestamp", java.time.Instant.now().toString(),
            "command", cmd,
            "results", results));

        return results;
    }

    public List<Map<String, Object>> getStatus() {
        List<Map<String, Object>> statuses = new ArrayList<>();
        for (String svc : KNOWN_SERVICES) {
            statuses.add(Map.of("service", svc, "chaos", ruleStore.snapshot(svc)));
        }
        return statuses;
    }

    public List<Object> getAuditLog() {
        return ruleStore.auditLog();
    }

    private List<String> resolveTargets(String service) {
        if ("all".equalsIgnoreCase(service)) return new ArrayList<>(KNOWN_SERVICES);
        return List.of(service);
    }
}
