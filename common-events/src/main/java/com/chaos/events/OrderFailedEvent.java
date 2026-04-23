package com.chaos.events;

import java.time.Instant;

public record OrderFailedEvent(
    String eventId,
    Instant occurredAt,
    Long userId,
    String product,
    String reason,
    String stage
) {
    public static OrderFailedEvent of(Long userId, String product, String reason, String stage) {
        return new OrderFailedEvent(
            java.util.UUID.randomUUID().toString(),
            Instant.now(),
            userId, product, reason, stage
        );
    }
}
