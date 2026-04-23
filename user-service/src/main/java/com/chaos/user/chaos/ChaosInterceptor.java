package com.chaos.user.chaos;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Random;

/**
 * Reads chaos settings from ChaosState and injects faults into this service.
 */
@Component
public class ChaosInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ChaosInterceptor.class);
    private final ChaosState state;
    private final Random random = new Random();

    public ChaosInterceptor(ChaosState state) {
        this.state = state;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if (req.getRequestURI().startsWith("/actuator")) return true;

        // Latency injection
        if (state.isLatencyEnabled()) {
            log.info("[CHAOS-USER] Injecting {}ms latency", state.getLatencyMs());
            Thread.sleep(state.getLatencyMs());
        }

        // Failure injection
        if (state.isFailureEnabled() && random.nextInt(100) < state.getFailureRate()) {
            log.warn("[CHAOS-USER] Injecting 500 failure");
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            res.getWriter().write("{\"error\":\"Chaos failure injected\",\"service\":\"user-service\"}");
            return false;
        }

        // Service down
        if (state.isServiceDown()) {
            log.warn("[CHAOS-USER] Service down mode active");
            res.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            res.getWriter().write("{\"error\":\"user-service is down (chaos)\"}");
            return false;
        }

        return true;
    }
}
