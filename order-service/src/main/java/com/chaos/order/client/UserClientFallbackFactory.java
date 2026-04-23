package com.chaos.order.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class UserClientFallbackFactory implements FallbackFactory<UserClient> {

    private static final Logger log = LoggerFactory.getLogger(UserClientFallbackFactory.class);

    @Override
    public UserClient create(Throwable cause) {
        return id -> {
            log.error("[FALLBACK] user-service unavailable for userId={}: {}", id, cause.getMessage());
            return Map.of(
                "id", id,
                "name", "Unknown User",
                "email", "unavailable",
                "fallback", true,
                "reason", cause.getMessage()
            );
        };
    }
}
