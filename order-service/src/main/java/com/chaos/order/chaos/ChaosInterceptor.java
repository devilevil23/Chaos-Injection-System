package com.chaos.order.chaos;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import java.util.Random;

@Component
public class ChaosInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ChaosInterceptor.class);
    private final ChaosState state;
    private final Random random = new Random();

    public ChaosInterceptor(ChaosState state) { this.state = state; }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if (req.getRequestURI().startsWith("/actuator")) return true;

        if (state.isLatencyEnabled()) {
            log.info("[CHAOS-ORDER] Injecting {}ms latency", state.getLatencyMs());
            Thread.sleep(state.getLatencyMs());
        }
        if (state.isFailureEnabled() && random.nextInt(100) < state.getFailureRate()) {
            log.warn("[CHAOS-ORDER] Injecting 500 failure");
            res.setStatus(500);
            res.getWriter().write("{\"error\":\"Chaos failure injected\",\"service\":\"order-service\"}");
            return false;
        }
        if (state.isServiceDown()) {
            log.warn("[CHAOS-ORDER] Service down mode");
            res.setStatus(503);
            res.getWriter().write("{\"error\":\"order-service is down (chaos)\"}");
            return false;
        }
        return true;
    }
}
