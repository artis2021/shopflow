package com.shopflow.order;

import com.shopflow.order.dto.CreateOrderRequest;
import com.shopflow.order.dto.OrderResponse;
import com.shopflow.order.dto.PayOrderRequest;
import com.shopflow.payment.PaymentResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/api/orders")
@Tag(name = "Orders", description = "Order lifecycle: create, pay, cancel, fulfill")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @Operation(summary = "Create an order and reserve stock (optimistic locking)")
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest request) {
        OrderResponse created = orderService.createOrder(request);
        return ResponseEntity.created(URI.create("/api/orders/" + created.id())).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an order by id")
    public OrderResponse get(@PathVariable Long id) {
        return orderService.getById(id);
    }

    @PostMapping("/{id}/pay")
    @Operation(summary = "Idempotently pay an order (Idempotency-Key header required)")
    public PaymentResponse pay(@PathVariable Long id,
                               @RequestHeader("Idempotency-Key") String idempotencyKey,
                               @Valid @RequestBody PayOrderRequest request) {
        return orderService.pay(id, idempotencyKey, request);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel an order and restore stock")
    public OrderResponse cancel(@PathVariable Long id) {
        return orderService.cancel(id);
    }

    @PostMapping("/{id}/fulfill")
    @Operation(summary = "Fulfill a paid order (PAID to FULFILLED)")
    public OrderResponse fulfill(@PathVariable Long id) {
        return orderService.fulfill(id);
    }
}
