package com.shopflow.order.dto;

import jakarta.validation.constraints.Positive;

/** Payment request body. The Idempotency-Key travels in a header, not here. */
public record PayOrderRequest(
        @Positive(message = "amountCents must be positive") long amountCents) {
}
