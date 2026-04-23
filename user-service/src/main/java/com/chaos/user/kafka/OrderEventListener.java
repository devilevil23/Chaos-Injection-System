package com.chaos.user.kafka;

import com.chaos.events.OrderCreatedEvent;
import com.chaos.events.OrderFailedEvent;
import com.chaos.events.Topics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * Consumes order events for notification/logging side-effects.
 * Idempotent via Redis-backed {@link IdempotencyService}.
 */
@Component
public class OrderEventListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventListener.class);

    private final IdempotencyService idempotency;
    private final Counter created;
    private final Counter failed;
    private final Counter duplicates;

    public OrderEventListener(IdempotencyService idempotency, MeterRegistry registry) {
        this.idempotency = idempotency;
        this.created = Counter.builder("user.events.order_created").register(registry);
        this.failed = Counter.builder("user.events.order_failed").register(registry);
        this.duplicates = Counter.builder("user.events.duplicates").register(registry);
    }

    @KafkaListener(topics = Topics.ORDERS_EVENTS, groupId = "user-service")
    public void onOrderEvent(Object payload, Acknowledgment ack) {
        try {
            if (payload instanceof OrderCreatedEvent e) {
                if (!idempotency.firstSeen(e.eventId())) {
                    duplicates.increment();
                    log.debug("[KAFKA-IN] skip duplicate OrderCreatedEvent id={}", e.eventId());
                } else {
                    created.increment();
                    log.info("[KAFKA-IN] notify: order {} created for user {} ({} x {})",
                            e.orderId(), e.userId(), e.quantity(), e.product());
                }
            } else if (payload instanceof OrderFailedEvent e) {
                if (!idempotency.firstSeen(e.eventId())) {
                    duplicates.increment();
                } else {
                    failed.increment();
                    log.warn("[KAFKA-IN] notify: order FAILED for user {} reason={} stage={}",
                            e.userId(), e.reason(), e.stage());
                }
            } else {
                log.warn("[KAFKA-IN] unknown payload type {}", payload == null ? "null" : payload.getClass());
            }
            ack.acknowledge();
        } catch (Exception ex) {
            log.error("[KAFKA-IN] failed to process event — will retry/DLT", ex);
            throw ex; // let DefaultErrorHandler route to DLT after backoff
        }
    }
}
