package com.chaos.control.service;

import com.chaos.control.model.ChaosCommand;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Integration test for {@link ChaosRuleStore} against a real Redis instance.
 * Verifies TTL-backed rule storage, snapshot shape, reset semantics, and audit log.
 */
@Testcontainers
class ChaosRuleStoreIT {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(
            DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);

    static LettuceConnectionFactory cf;
    static RedisTemplate<String, Object> redis;
    static StringRedisTemplate stringRedis;
    static ChaosRuleStore store;

    @BeforeAll
    static void setup() {
        RedisStandaloneConfiguration cfg = new RedisStandaloneConfiguration(
                REDIS.getHost(), REDIS.getMappedPort(6379));
        cf = new LettuceConnectionFactory(cfg);
        cf.afterPropertiesSet();

        redis = new RedisTemplate<>();
        redis.setConnectionFactory(cf);
        redis.setKeySerializer(new StringRedisSerializer());
        redis.setValueSerializer(new GenericJackson2JsonRedisSerializer(objectMapper()));
        redis.setHashKeySerializer(new StringRedisSerializer());
        redis.setHashValueSerializer(new GenericJackson2JsonRedisSerializer(objectMapper()));
        redis.afterPropertiesSet();

        stringRedis = new StringRedisTemplate(cf);
        store = new ChaosRuleStore(redis, stringRedis);
    }

    @AfterAll
    static void tearDown() {
        if (cf != null) cf.destroy();
    }

    @BeforeEach
    void flush() {
        cf.getConnection().serverCommands().flushDb();
    }

    @Test
    void upsertStoresRuleWithTtlAndSnapshotReadsItBack() {
        ChaosCommand cmd = new ChaosCommand(
                "user-service", "latency", true, 300, 0, 60L);

        store.upsert("user-service", cmd);

        Map<String, Object> snap = store.snapshot("user-service");
        assertThat(snap.get("service")).isEqualTo("user-service");
        assertThat(snap.get("latencyEnabled")).isEqualTo(Boolean.TRUE);
        assertThat(snap.get("failureEnabled")).isEqualTo(Boolean.FALSE);

        @SuppressWarnings("unchecked")
        Map<String, Object> rules = (Map<String, Object>) snap.get("activeRules");
        assertThat(rules).containsKey("latency");

        @SuppressWarnings("unchecked")
        Map<String, Object> latencyEntry = (Map<String, Object>) rules.get("latency");
        Long ttlLeft = (Long) latencyEntry.get("ttlSecondsLeft");
        assertThat(ttlLeft).isBetween(1L, 60L);
    }

    @Test
    void resetRemovesAllRuleVariantsForService() {
        store.upsert("user-service", new ChaosCommand(
                "user-service", "latency", true, 200, 0, 60L));
        store.upsert("user-service", new ChaosCommand(
                "user-service", "failure", true, 0, 50, 60L));
        store.upsert("user-service", new ChaosCommand(
                "user-service", "reset", false, 0, 0, 60L));

        Map<String, Object> snap = store.snapshot("user-service");
        @SuppressWarnings("unchecked")
        Map<String, Object> rules = (Map<String, Object>) snap.get("activeRules");
        assertThat(rules).isEmpty();
        assertThat(snap.get("latencyEnabled")).isEqualTo(Boolean.FALSE);
        assertThat(snap.get("failureEnabled")).isEqualTo(Boolean.FALSE);
    }

    @Test
    void auditLogPreservesInsertionOrderNewestFirst() {
        store.appendAudit(Map.of("command", Map.of("service", "a"), "seq", 1));
        store.appendAudit(Map.of("command", Map.of("service", "b"), "seq", 2));
        store.appendAudit(Map.of("command", Map.of("service", "c"), "seq", 3));

        List<Object> log = store.auditLog();
        assertThat(log).hasSize(3);

        @SuppressWarnings("unchecked")
        Map<String, Object> first = (Map<String, Object>) log.get(0);
        assertThat(first.get("seq")).isEqualTo(3);
    }

    @Test
    void shortTtlRuleExpiresAndDisappearsFromSnapshot() {
        store.upsert("order-service", new ChaosCommand(
                "order-service", "latency", true, 100, 0, 2L));

        await().atMost(java.time.Duration.ofSeconds(6)).untilAsserted(() -> {
            @SuppressWarnings("unchecked")
            Map<String, Object> rules = (Map<String, Object>) store.snapshot("order-service").get("activeRules");
            assertThat(rules).isEmpty();
        });
    }

    private static ObjectMapper objectMapper() {
        ObjectMapper m = new ObjectMapper();
        m.registerModule(new JavaTimeModule());
        m.activateDefaultTyping(BasicPolymorphicTypeValidator.builder().allowIfBaseType(Object.class).build(),
                ObjectMapper.DefaultTyping.NON_FINAL);
        return m;
    }
}
