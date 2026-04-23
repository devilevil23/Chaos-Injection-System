package com.chaos.user.chaos;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/chaos/user-service")
@Tag(name = "Chaos - User Service", description = "Inject failures into user-service")
public class ChaosController {

    private final ChaosState state;

    public ChaosController(ChaosState state) {
        this.state = state;
    }

    @GetMapping("/status")
    public ChaosState.Snapshot status() { return state.snapshot(); }

    @PostMapping("/latency")
    public ResponseEntity<Map<String, Object>> latency(@RequestParam boolean enabled,
                                                        @RequestParam(defaultValue = "2000") long ms,
                                                        @RequestParam(defaultValue = "300") long ttl) {
        state.writeRule("latency", enabled, ms, 0, ttl);
        return ResponseEntity.ok(Map.of("latencyEnabled", enabled, "latencyMs", ms, "ttlSeconds", ttl));
    }

    @PostMapping("/failure")
    public ResponseEntity<Map<String, Object>> failure(@RequestParam boolean enabled,
                                                        @RequestParam(defaultValue = "50") int rate,
                                                        @RequestParam(defaultValue = "300") long ttl) {
        state.writeRule("failure", enabled, 0, rate, ttl);
        return ResponseEntity.ok(Map.of("failureEnabled", enabled, "failureRate", rate, "ttlSeconds", ttl));
    }

    @PostMapping("/service-down")
    public ResponseEntity<Map<String, Object>> serviceDown(@RequestParam boolean enabled,
                                                            @RequestParam(defaultValue = "300") long ttl) {
        state.writeRule("service-down", enabled, 0, 0, ttl);
        return ResponseEntity.ok(Map.of("serviceDown", enabled, "ttlSeconds", ttl));
    }

    @PostMapping("/reset")
    public ResponseEntity<Map<String, String>> reset() {
        state.reset();
        return ResponseEntity.ok(Map.of("message", "user-service chaos reset"));
    }
}
