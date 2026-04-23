package com.chaos.user.chaos;

import com.chaos.events.FailureInjectedEvent;
import com.chaos.events.Topics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Reacts to FailureInjectedEvent on chaos.events for THIS service.
 * Rules are persisted in Redis by chaos-service already — this handler just
 * (a) invalidates the local ChaosState cache so the change is picked up immediately,
 * (b) emits a metric for observability.
 */
@Component
public class ChaosEventListener {

    private static final Logger log = LoggerFactory.getLogger(ChaosEventListener.class);

    private final ChaosState chaosState;
    private final Counter appliedCounter;

    public ChaosEventListener(ChaosState chaosState, MeterRegistry registry) {
        this.chaosState = chaosState;
        this.appliedCounter = Counter.builder("chaos.events.applied")
                .tag("service", ChaosState.SERVICE_NAME)
                .register(registry);
    }

    @KafkaListener(topics = Topics.CHAOS_EVENTS, groupId = "user-service-chaos")
    public void onChaos(FailureInjectedEvent event) {
        String target = event.targetService();
        if (!"all".equalsIgnoreCase(target) && !ChaosState.SERVICE_NAME.equals(target)) {
            return;
        }
        appliedCounter.increment();
        // Force refresh on next getter call
        chaosState.snapshot();
        log.info("[CHAOS-EVT] applied type={} enabled={} ttl={}s eventId={}",
                event.type(), event.enabled(), event.ttlSeconds(), event.eventId());
    }
}
