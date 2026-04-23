package com.chaos.events;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderCreatedEvent(
    String eventId,
    Instant occurredAt,
    Long orderId,
    Long userId,
    String product,
    Integer quantity,
    BigDecimal price,
    String status
) {
    public static OrderCreatedEvent of(Long orderId, Long userId, String product,
                                       Integer quantity, BigDecimal price, String status) {
        return new OrderCreatedEvent(
            java.util.UUID.randomUUID().toString(),
            Instant.now(),
            orderId, userId, product, quantity, price, status
        );
    }
}
