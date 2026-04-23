package com.chaos.control.service;

import com.chaos.control.model.ChaosCommand;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.*;

/**
 * Redis-backed chaos rule store.
 * Key: chaos:rule:{service}:{type}
 * TTL: from ChaosCommand.ttlSeconds (rules auto-expire).
 */
@Component
public class ChaosRuleStore {

    public static final String KEY_PREFIX = "chaos:rule:";
    public static final String AUDIT_KEY = "chaos:audit";
    public static final int AUDIT_MAX = 200;

    private static final Logger log = LoggerFactory.getLogger(ChaosRuleStore.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final RedisTemplate<String, Object> redis;
    private final StringRedisTemplate stringRedis;
    private final ObjectMapper auditMapper;

    public ChaosRuleStore(RedisTemplate<String, Object> redis, StringRedisTemplate stringRedis) {
        this.redis = redis;
        this.stringRedis = stringRedis;
        this.auditMapper = new ObjectMapper()
                .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
    }

    public void upsert(String service, ChaosCommand cmd) {
        String key = key(service, cmd.type());
        if ("reset".equals(cmd.type()) || !cmd.enabled()) {
            // reset or disable => remove all rule variants for this service
            for (String t : List.of("latency", "failure", "service-down")) {
                redis.delete(key(service, t));
            }
            return;
        }
        Map<String, Object> rule = new HashMap<>();
        rule.put("service", service);
        rule.put("type", cmd.type());
        rule.put("enabled", cmd.enabled());
        rule.put("latencyMs", cmd.latencyMs());
        rule.put("failureRate", cmd.failureRate());
        rule.put("ttlSeconds", cmd.ttlSeconds());
        rule.put("updatedAt", java.time.Instant.now().toString());
        redis.opsForValue().set(key, rule, Duration.ofSeconds(cmd.ttlSeconds()));
    }

    public Map<String, Object> snapshot(String service) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("service", service);
        Map<String, Object> rules = new LinkedHashMap<>();
        for (String t : List.of("latency", "failure", "service-down")) {
            Object v = redis.opsForValue().get(key(service, t));
            Long ttl = redis.getExpire(key(service, t));
            if (v != null) {
                Map<String, Object> entry = new HashMap<>();
                entry.put("rule", v);
                entry.put("ttlSecondsLeft", ttl);
                rules.put(t, entry);
            }
        }
        out.put("activeRules", rules);
        out.put("latencyEnabled", rules.containsKey("latency"));
        out.put("failureEnabled", rules.containsKey("failure"));
        out.put("serviceDown", rules.containsKey("service-down"));
        return out;
    }

    public void appendAudit(Map<String, Object> entry) {
        try {
            String json = auditMapper.writeValueAsString(entry);
            stringRedis.opsForList().leftPush(AUDIT_KEY, json);
            stringRedis.opsForList().trim(AUDIT_KEY, 0, AUDIT_MAX - 1);
        } catch (Exception e) {
            log.warn("Failed to append audit entry: {}", e.getMessage());
        }
    }

    public List<Object> auditLog() {
        List<String> items = stringRedis.opsForList().range(AUDIT_KEY, 0, AUDIT_MAX - 1);
        if (items == null || items.isEmpty()) return List.of();
        List<Object> out = new ArrayList<>(items.size());
        for (String s : items) {
            try {
                out.add(auditMapper.readValue(s, MAP_TYPE));
            } catch (Exception e) {
                out.add(Map.of("raw", s, "parseError", e.getMessage()));
            }
        }
        return out;
    }

    private String key(String service, String type) {
        return KEY_PREFIX + service + ":" + type;
    }
}
