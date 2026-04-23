package com.chaos.user.kafka;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Redis-backed deduplication for Kafka consumers.
 * Uses SETNX with TTL so already-processed event IDs are rejected for a bounded window.
 */
@Component
public class IdempotencyService {

    private static final String KEY_PREFIX = "processed:event:";
    private static final Duration TTL = Duration.ofHours(6);

    private final RedisTemplate<String, Object> redis;

    public IdempotencyService(RedisTemplate<String, Object> redis) {
        this.redis = redis;
    }

    /** @return true if this is the first time we've seen this eventId. */
    public boolean firstSeen(String eventId) {
        Boolean stored = redis.opsForValue().setIfAbsent(KEY_PREFIX + eventId, "1", TTL);
        return Boolean.TRUE.equals(stored);
    }
}
