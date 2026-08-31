package com.shopflow.checkout;

import com.shopflow.order.dto.CreateOrderRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * A one-shot checkout: reserve stock, take payment, and confirm the order in a
 * single orchestrated saga. The idempotency key guards the payment step so a
 * retried checkout does not charge twice.
 */
public record CheckoutRequest(
        @NotNull Long userId,
        @NotEmpty @Valid List<CreateOrderRequest.Item> items,
        @NotNull String idempotencyKey) {
}
