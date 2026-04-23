package com.chaos.gateway.controller;

import com.chaos.gateway.security.JwtUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "JWT token management")
public class AuthController {

    private final JwtUtil jwtUtil;

    public AuthController(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @PostMapping("/login")
    @Operation(summary = "Login and get JWT token")
    public ResponseEntity<Map<String, String>> login(@RequestBody LoginRequest request) {
        // Demo: accept admin/admin or user/user
        if ("admin".equals(request.username()) && "admin".equals(request.password())) {
            return ResponseEntity.ok(Map.of(
                "token", jwtUtil.generateToken(request.username(), "ADMIN"),
                "role", "ADMIN"
            ));
        }
        if ("user".equals(request.username()) && "user".equals(request.password())) {
            return ResponseEntity.ok(Map.of(
                "token", jwtUtil.generateToken(request.username(), "USER"),
                "role", "USER"
            ));
        }
        return ResponseEntity.status(401).body(Map.of("error", "Invalid credentials"));
    }

    public record LoginRequest(String username, String password) {}
}
