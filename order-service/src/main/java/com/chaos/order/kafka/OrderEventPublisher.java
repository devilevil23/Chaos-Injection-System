package com.chaos.order.kafka;

import com.chaos.events.OrderCreatedEvent;
import com.chaos.events.OrderFailedEvent;
import com.chaos.events.Topics;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.concurrent.CompletableFuture;

@Component
public class OrderEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderEventPublisher.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public OrderEventPublisher(KafkaTemplate<String, Object> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Retry(name = "kafkaPublish")
    public void publishCreated(OrderCreatedEvent event) {
        String key = String.valueOf(event.orderId());
        CompletableFuture<SendResult<String, Object>> future =
                kafkaTemplate.send(Topics.ORDERS_EVENTS, key, event);
        future.whenComplete((res, ex) -> {
            if (ex != null) {
                log.error("[KAFKA-OUT] OrderCreatedEvent publish failed id={} err={}",
                        event.eventId(), ex.getMessage());
            } else {
                log.info("[KAFKA-OUT] OrderCreatedEvent id={} orderId={} partition={} offset={}",
                        event.eventId(), event.orderId(),
                        res.getRecordMetadata().partition(), res.getRecordMetadata().offset());
            }
        });
    }

    @Retry(name = "kafkaPublish")
    public void publishFailed(OrderFailedEvent event) {
        String key = String.valueOf(event.userId());
        kafkaTemplate.send(Topics.ORDERS_EVENTS, key, event).whenComplete((res, ex) -> {
            if (ex != null) {
                log.error("[KAFKA-OUT] OrderFailedEvent publish failed id={} err={}",
                        event.eventId(), ex.getMessage());
            } else {
                log.warn("[KAFKA-OUT] OrderFailedEvent id={} userId={} reason={}",
                        event.eventId(), event.userId(), event.reason());
            }
        });
    }
}
