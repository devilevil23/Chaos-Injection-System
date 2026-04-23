package com.chaos.order.controller;

import com.chaos.order.dto.OrderRequest;
import com.chaos.order.dto.OrderResponse;
import com.chaos.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Order management APIs")
public class OrderController {

    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Get all orders")
    public List<OrderResponse> getAll() { return service.findAll(); }

    @GetMapping("/{id}")
    @Operation(summary = "Get order by ID")
    public OrderResponse getById(@PathVariable Long id) { return service.findById(id); }

    @GetMapping("/user/{userId}")
    @Operation(summary = "Get orders by user ID")
    public List<OrderResponse> getByUser(@PathVariable Long userId) { return service.findByUserId(userId); }

    @PostMapping
    @Operation(summary = "Create a new order (calls user-service via Feign)")
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody OrderRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(req));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Update order status")
    public OrderResponse updateStatus(@PathVariable Long id, @RequestParam String status) {
        return service.updateStatus(id, status);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete order")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
