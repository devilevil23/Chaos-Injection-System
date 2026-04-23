package com.chaos.control.cdc;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps rolling CDC counts in Redis (for `/chaos/cdc/stats`) and Micrometer
 * (for Prometheus/Grafana). Counters are per (table, op).
 */
@Component
public class CdcMetricsAggregator {

    public static final String REDIS_KEY_PREFIX = "cdc:count:";
    private static final Duration KEY_TTL = Duration.ofHours(24);

    private final RedisTemplate<String, Object> redis;
    private final MeterRegistry registry;
    private final Map<String, Counter> counters = new ConcurrentHashMap<>();

    public CdcMetricsAggregator(RedisTemplate<String, Object> redis, MeterRegistry registry) {
        this.redis = redis;
        this.registry = registry;
    }

    public void record(String table, String op) {
        counter(table, op).increment();
        String key = REDIS_KEY_PREFIX + table + ":" + op;
        Long val = redis.opsForValue().increment(key);
        if (val != null && val == 1L) {
            redis.expire(key, KEY_TTL);
        }
    }

    private Counter counter(String table, String op) {
        return counters.computeIfAbsent(table + ":" + op, k ->
                Counter.builder("cdc.events")
                        .tag("table", table)
                        .tag("op", op)
                        .register(registry));
    }

    public Map<String, Object> snapshot() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String table : new String[]{"users", "orders"}) {
            Map<String, Object> perTable = new LinkedHashMap<>();
            for (String op : new String[]{"c", "u", "d", "r"}) {
                Object v = redis.opsForValue().get(REDIS_KEY_PREFIX + table + ":" + op);
                perTable.put(op, v == null ? 0L : v);
            }
            out.put(table, perTable);
        }
        return out;
    }
}
