package com.chaos.order.service;

import com.chaos.events.OrderCreatedEvent;
import com.chaos.events.OrderFailedEvent;
import com.chaos.order.client.UserClient;
import com.chaos.order.dto.OrderRequest;
import com.chaos.order.dto.OrderResponse;
import com.chaos.order.entity.Order;
import com.chaos.order.kafka.OrderEventPublisher;
import com.chaos.order.repository.OrderRepository;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository repo;
    private final UserClient userClient;
    private final OrderEventPublisher eventPublisher;

    public OrderService(OrderRepository repo, UserClient userClient, OrderEventPublisher eventPublisher) {
        this.repo = repo;
        this.userClient = userClient;
        this.eventPublisher = eventPublisher;
    }

    public List<OrderResponse> findAll() {
        return repo.findAll().stream().map(OrderResponse::from).toList();
    }

    @Cacheable(value = "ordersByUser", key = "#userId")
    public List<OrderResponse> findByUserId(Long userId) {
        return repo.findByUserId(userId).stream().map(OrderResponse::from).toList();
    }

    @Cacheable(value = "orders", key = "#id")
    public OrderResponse findById(Long id) {
        return repo.findById(id)
                .map(OrderResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + id));
    }

    @CircuitBreaker(name = "userServiceClient", fallbackMethod = "createOrderFallback")
    @CacheEvict(value = "ordersByUser", key = "#req.userId()")
    public OrderResponse create(OrderRequest req) {
        // Validate user exists via Feign (circuit-breaker protected)
        Map<String, Object> user = userClient.getUserById(req.userId());
        if (Boolean.TRUE.equals(user.get("fallback"))) {
            log.warn("User service fallback triggered for userId={}", req.userId());
        }

        Order order = new Order(req.userId(), req.product(), req.quantity(), req.price());
        Order saved = repo.save(order);
        OrderResponse response = OrderResponse.from(saved);

        eventPublisher.publishCreated(OrderCreatedEvent.of(
                saved.getId(), saved.getUserId(), saved.getProduct(),
                saved.getQuantity(), saved.getPrice(), saved.getStatus().name()));

        return response;
    }

    public OrderResponse createOrderFallback(OrderRequest req, Throwable ex) {
        log.error("Order creation fallback: {}", ex.getMessage());
        eventPublisher.publishFailed(OrderFailedEvent.of(
                req.userId(), req.product(), ex.getMessage(), "user-validation"));
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Cannot create order — user-service unavailable: " + ex.getMessage());
    }

    @CacheEvict(value = {"orders", "ordersByUser"}, allEntries = true)
    public OrderResponse updateStatus(Long id, String status) {
        Order order = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + id));
        order.setStatus(Order.OrderStatus.valueOf(status.toUpperCase()));
        return OrderResponse.from(repo.save(order));
    }

    @CacheEvict(value = {"orders", "ordersByUser"}, allEntries = true)
    public void delete(Long id) {
        if (!repo.existsById(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + id);
        }
        repo.deleteById(id);
    }
}
