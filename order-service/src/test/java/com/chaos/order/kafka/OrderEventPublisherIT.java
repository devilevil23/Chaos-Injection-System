package com.chaos.order.kafka;

import com.chaos.events.OrderCreatedEvent;
import com.chaos.events.Topics;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies that {@link OrderEventPublisher} publishes {@code OrderCreatedEvent}
 * to {@link Topics#ORDERS_EVENTS} and the payload round-trips through Kafka
 * using the same JSON (de)serializers wired in production.
 * <p>
 * Uses an in-JVM {@link EmbeddedKafkaBroker} (from {@code spring-kafka-test}) so
 * the test runs without Docker and coexists with the full compose stack.
 */
class OrderEventPublisherIT {

    static EmbeddedKafkaBroker broker;
    static KafkaTemplate<String, Object> template;

    @BeforeAll
    static void setup() {
        broker = new EmbeddedKafkaKraftBroker(1, 3, Topics.ORDERS_EVENTS);
        broker.afterPropertiesSet();

        Map<String, Object> producerProps = new HashMap<>();
        producerProps.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString());
        producerProps.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        producerProps.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        producerProps.put(ProducerConfig.ACKS_CONFIG, "all");
        template = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(producerProps));
    }

    @AfterAll
    static void tearDown() {
        if (template != null) template.destroy();
        if (broker != null) broker.destroy();
    }

    @Test
    void publishesOrderCreatedEventToOrdersEventsTopic() {
        OrderEventPublisher publisher = new OrderEventPublisher(template);
        OrderCreatedEvent event = OrderCreatedEvent.of(
                42L, 7L, "Widget", 3, new BigDecimal("19.99"), "PENDING");

        publisher.publishCreated(event);
        template.flush();

        try (KafkaConsumer<String, OrderCreatedEvent> consumer = consumer()) {
            consumer.subscribe(List.of(Topics.ORDERS_EVENTS));
            OrderCreatedEvent received = pollSingle(consumer);

            assertThat(received).isNotNull();
            assertThat(received.orderId()).isEqualTo(42L);
            assertThat(received.userId()).isEqualTo(7L);
            assertThat(received.product()).isEqualTo("Widget");
            assertThat(received.quantity()).isEqualTo(3);
            assertThat(received.price()).isEqualByComparingTo("19.99");
            assertThat(received.status()).isEqualTo("PENDING");
            assertThat(received.eventId()).isEqualTo(event.eventId());
        }
    }

    private static KafkaConsumer<String, OrderCreatedEvent> consumer() {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "order-it-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JsonDeserializer.class);
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "com.chaos.events");
        props.put(JsonDeserializer.VALUE_DEFAULT_TYPE, OrderCreatedEvent.class.getName());
        props.put(JsonDeserializer.USE_TYPE_INFO_HEADERS, "false");
        return new KafkaConsumer<>(props);
    }

    private static OrderCreatedEvent pollSingle(KafkaConsumer<String, OrderCreatedEvent> consumer) {
        long deadline = System.currentTimeMillis() + 15_000L;
        while (System.currentTimeMillis() < deadline) {
            ConsumerRecords<String, OrderCreatedEvent> records = consumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, OrderCreatedEvent> r : records) {
                return r.value();
            }
        }
        return null;
    }
}
