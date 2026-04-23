package com.chaos.events;

import java.time.Instant;

/**
 * Published by chaos-service whenever a chaos rule is applied/reset.
 * Services listening to {@code chaos.events} mirror the rule locally
 * (TTL is governed by Redis; this event is the notification).
 */
public record FailureInjectedEvent(
    String eventId,
    Instant occurredAt,
    String targetService,   // "user-service" | "order-service" | "all"
    String type,            // "latency" | "failure" | "service-down" | "reset"
    boolean enabled,
    long latencyMs,
    int failureRate,
    long ttlSeconds,        // how long the rule should live in Redis
    String issuedBy
) {
    public static FailureInjectedEvent of(String targetService, String type, boolean enabled,
                                          long latencyMs, int failureRate, long ttlSeconds, String issuedBy) {
        return new FailureInjectedEvent(
            java.util.UUID.randomUUID().toString(),
            Instant.now(),
            targetService, type, enabled, latencyMs, failureRate, ttlSeconds, issuedBy
        );
    }
}
