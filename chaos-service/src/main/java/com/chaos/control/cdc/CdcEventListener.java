package com.chaos.control.cdc;

import com.chaos.events.Topics;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Consumes Debezium CDC topics for users & orders tables, aggregates counts,
 * and republishes a compact summary to the {@code system.metrics} topic.
 *
 * Debezium JSON (post-unwrap) looks like:
 *   { "id": 1, "name": "...", "__deleted": "false", ... }
 * When ExtractNewRecordState is configured with delete.handling.mode=rewrite,
 * delete rows arrive with {@code __deleted: "true"}.
 */
@Component
public class CdcEventListener {

    private static final Logger log = LoggerFactory.getLogger(CdcEventListener.class);

    private final ObjectMapper mapper = new ObjectMapper();
    private final CdcMetricsAggregator aggregator;
    private final KafkaTemplate<String, Object> kafkaTemplate;

    public CdcEventListener(CdcMetricsAggregator aggregator,
                            KafkaTemplate<String, Object> kafkaTemplate) {
        this.aggregator = aggregator;
        this.kafkaTemplate = kafkaTemplate;
    }

    @KafkaListener(topics = Topics.CDC_USERS,
                   groupId = "chaos-service-cdc-users",
                   containerFactory = "cdcKafkaListenerContainerFactory")
    public void onUsers(String payload) {
        handle("users", payload);
    }

    @KafkaListener(topics = Topics.CDC_ORDERS,
                   groupId = "chaos-service-cdc-orders",
                   containerFactory = "cdcKafkaListenerContainerFactory")
    public void onOrders(String payload) {
        handle("orders", payload);
    }

    private void handle(String table, String payload) {
        if (payload == null || payload.isBlank()) return;
        try {
            JsonNode root = mapper.readTree(payload);
            String op = inferOp(root);
            aggregator.record(table, op);
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("source", "cdc");
            summary.put("table", table);
            summary.put("op", op);
            summary.put("pk", extractPk(root));
            summary.put("at", java.time.Instant.now().toString());
            kafkaTemplate.send(Topics.SYSTEM_METRICS, table, summary);
            log.debug("[CDC] table={} op={} pk={}", table, op, summary.get("pk"));
        } catch (Exception e) {
            log.warn("[CDC] failed to process payload on table={}: {}", table, e.toString());
        }
    }

    /**
     * Op code, matching Debezium convention:
     *   c=create, u=update, d=delete, r=snapshot-read.
     * After ExtractNewRecordState we only see the row itself, so we
     * use the __deleted flag and fall back to "u" for unknown.
     */
    private static String inferOp(JsonNode root) {
        JsonNode deleted = root.get("__deleted");
        if (deleted != null && "true".equalsIgnoreCase(deleted.asText())) return "d";
        JsonNode op = root.get("__op");
        if (op != null && !op.asText().isBlank()) return op.asText();
        return "u";
    }

    private static Object extractPk(JsonNode root) {
        for (String field : new String[]{"id", "user_id", "order_id"}) {
            JsonNode v = root.get(field);
            if (v != null && !v.isNull()) return v.asText();
        }
        return null;
    }
}
