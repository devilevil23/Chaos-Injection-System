package com.chaos.control.model;

public record ChaosCommand(
    String service,       // "user-service" | "order-service" | "all"
    String type,          // "latency" | "failure" | "service-down" | "reset"
    boolean enabled,
    long latencyMs,
    int failureRate,
    Long ttlSeconds       // optional; defaults to 300 when null/<=0
) {
    public ChaosCommand {
        if (latencyMs < 0) latencyMs = 0;
        if (failureRate < 0) failureRate = 0;
        if (failureRate > 100) failureRate = 100;
        if (ttlSeconds == null || ttlSeconds <= 0) ttlSeconds = 300L;
    }

    public ChaosCommand(String service, String type, boolean enabled, long latencyMs, int failureRate) {
        this(service, type, enabled, latencyMs, failureRate, 300L);
    }
}
