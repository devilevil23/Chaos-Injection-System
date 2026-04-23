package com.chaos.user.dto;

import com.chaos.user.entity.User;
import java.time.Instant;

public record UserResponse(Long id, String name, String email, Instant createdAt, boolean active) {
    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getName(), u.getEmail(), u.getCreatedAt(), u.isActive());
    }
}
