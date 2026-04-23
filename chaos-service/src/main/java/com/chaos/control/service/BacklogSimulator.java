package com.chaos.control.service;

import com.chaos.events.OrderCreatedEvent;
import com.chaos.events.Topics;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Generates synthetic OrderCreatedEvent messages to simulate a backlog on
 * {@code orders.events}. Intended for exercising consumer lag, DLT, and
 * back-pressure dashboards; not for production traffic.
 */
@Service
public class BacklogSimulator {

    private static final Logger log = LoggerFactory.getLogger(BacklogSimulator.class);

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final Counter publishedCounter;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "backlog-simulator");
        t.setDaemon(true);
        return t;
    });
    private final AtomicReference<Run> currentRun = new AtomicReference<>();

    public BacklogSimulator(KafkaTemplate<String, Object> kafkaTemplate, MeterRegistry registry) {
        this.kafkaTemplate = kafkaTemplate;
        this.publishedCounter = Counter.builder("chaos.backlog.published")
                .description("Synthetic backlog events published by BacklogSimulator")
                .register(registry);
    }

    public Map<String, Object> start(int total, int ratePerSecond) {
        int safeTotal = Math.max(1, Math.min(total, 100_000));
        int safeRate = Math.max(1, Math.min(ratePerSecond, 5_000));
        Run run = currentRun.get();
        if (run != null && !run.done) {
            return Map.of("status", "REJECTED", "reason", "simulation already running",
                    "progress", run.published.get(), "total", run.total);
        }
        Run newRun = new Run(safeTotal, safeRate);
        currentRun.set(newRun);
        executor.submit(() -> runSimulation(newRun));
        return Map.of("status", "STARTED", "total", safeTotal, "ratePerSecond", safeRate);
    }

    public Map<String, Object> status() {
        Run run = currentRun.get();
        if (run == null) return Map.of("status", "IDLE");
        return Map.of(
                "status", run.done ? "COMPLETE" : "RUNNING",
                "published", run.published.get(),
                "failed", run.failed.get(),
                "total", run.total,
                "ratePerSecond", run.ratePerSecond);
    }

    public Map<String, Object> stop() {
        Run run = currentRun.get();
        if (run == null || run.done) return Map.of("status", "IDLE");
        run.cancelled = true;
        return Map.of("status", "STOPPING", "published", run.published.get());
    }

    private void runSimulation(Run run) {
        long intervalNanos = 1_000_000_000L / run.ratePerSecond;
        long nextTick = System.nanoTime();
        try {
            for (int i = 0; i < run.total && !run.cancelled; i++) {
                OrderCreatedEvent event = OrderCreatedEvent.of(
                        (long) i, (long) (i % 100 + 1),
                        "backlog-product-" + (i % 20),
                        1 + (i % 5),
                        BigDecimal.valueOf(10 + (i % 50)),
                        "BACKLOG");
                try {
                    kafkaTemplate.send(Topics.ORDERS_EVENTS, String.valueOf(event.orderId()), event);
                    run.published.incrementAndGet();
                    publishedCounter.increment();
                } catch (Exception e) {
                    run.failed.incrementAndGet();
                    log.warn("[BACKLOG] publish failed: {}", e.toString());
                }
                nextTick += intervalNanos;
                long sleepNanos = nextTick - System.nanoTime();
                if (sleepNanos > 0) {
                    long ms = sleepNanos / 1_000_000L;
                    int ns = (int) (sleepNanos % 1_000_000L);
                    Thread.sleep(ms, ns);
                }
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } finally {
            run.done = true;
            log.info("[BACKLOG] finished: published={} failed={} cancelled={}",
                    run.published.get(), run.failed.get(), run.cancelled);
        }
    }

    private static final class Run {
        final int total;
        final int ratePerSecond;
        final AtomicInteger published = new AtomicInteger();
        final AtomicInteger failed = new AtomicInteger();
        volatile boolean done;
        volatile boolean cancelled;
        Run(int total, int ratePerSecond) {
            this.total = total;
            this.ratePerSecond = ratePerSecond;
        }
    }
}
