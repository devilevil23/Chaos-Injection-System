package com.chaos.user.chaos;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Redis-backed chaos rule view for this service.
 * Rules are written by chaos-service with TTL; reads are cached locally for 250ms to
 * avoid hitting Redis on every request.
 */
@Component
public class ChaosState {

    public static final String SERVICE_NAME = "user-service";
    private static final String KEY_PREFIX = "chaos:rule:" + SERVICE_NAME + ":";
    private static final long CACHE_MS = 250;

    private final RedisTemplate<String, Object> redis;

    private volatile long lastRefresh;
    private volatile boolean latencyEnabled;
    private volatile long latencyMs = 1000;
    private volatile boolean failureEnabled;
    private volatile int failureRate = 50;
    private volatile boolean serviceDown;

    public ChaosState(RedisTemplate<String, Object> redis) {
        this.redis = redis;
    }

    private synchronized void refreshIfStale() {
        long now = System.currentTimeMillis();
        if (now - lastRefresh < CACHE_MS) return;
        Map<String, Object> latency = read("latency");
        Map<String, Object> failure = read("failure");
        Map<String, Object> down = read("service-down");
        latencyEnabled = latency != null && bool(latency.get("enabled"));
        latencyMs = latency == null ? latencyMs : asLong(latency.get("latencyMs"), latencyMs);
        failureEnabled = failure != null && bool(failure.get("enabled"));
        failureRate = failure == null ? failureRate : asInt(failure.get("failureRate"), failureRate);
        serviceDown = down != null && bool(down.get("enabled"));
        lastRefresh = now;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> read(String type) {
        Object v = redis.opsForValue().get(KEY_PREFIX + type);
        return v instanceof Map<?, ?> m ? (Map<String, Object>) m : null;
    }

    public boolean isLatencyEnabled() { refreshIfStale(); return latencyEnabled; }
    public long getLatencyMs()        { refreshIfStale(); return latencyMs; }
    public boolean isFailureEnabled() { refreshIfStale(); return failureEnabled; }
    public int getFailureRate()       { refreshIfStale(); return failureRate; }
    public boolean isServiceDown()    { refreshIfStale(); return serviceDown; }

    /** Direct mutation used by the local ChaosController REST endpoint (writes to Redis). */
    public void writeRule(String type, boolean enabled, long ms, int rate, long ttlSeconds) {
        String key = KEY_PREFIX + type;
        if (!enabled || "reset".equals(type)) {
            for (String t : List.of("latency", "failure", "service-down")) {
                redis.delete(KEY_PREFIX + t);
            }
        } else {
            redis.opsForValue().set(key, Map.of(
                "service", SERVICE_NAME,
                "type", type,
                "enabled", true,
                "latencyMs", ms,
                "failureRate", rate,
                "ttlSeconds", ttlSeconds,
                "updatedAt", java.time.Instant.now().toString()
            ), Duration.ofSeconds(ttlSeconds <= 0 ? 300 : ttlSeconds));
        }
        lastRefresh = 0;
    }

    public record Snapshot(boolean latencyEnabled, long latencyMs,
                           boolean failureEnabled, int failureRate, boolean serviceDown) {}

    public Snapshot snapshot() {
        refreshIfStale();
        return new Snapshot(latencyEnabled, latencyMs, failureEnabled, failureRate, serviceDown);
    }

    public void reset() { writeRule("reset", false, 0, 0, 0); }

    private static boolean bool(Object o) { return o instanceof Boolean b && b; }
    private static long asLong(Object o, long dflt) {
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(o)); } catch (Exception e) { return dflt; }
    }
    private static int asInt(Object o, int dflt) {
        if (o instanceof Number n) return n.intValue();
        try { return Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return dflt; }
    }
}
