package com.chaos.order.dto;

import com.chaos.order.entity.Order;
import java.math.BigDecimal;
import java.time.Instant;

public record OrderResponse(
    Long id, Long userId, String product,
    Integer quantity, BigDecimal price,
    String status, Instant createdAt
) {
    public static OrderResponse from(Order o) {
        return new OrderResponse(o.getId(), o.getUserId(), o.getProduct(),
                o.getQuantity(), o.getPrice(), o.getStatus().name(), o.getCreatedAt());
    }
}
