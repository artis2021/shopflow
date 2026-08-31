package com.shopflow.payment;

import java.time.Instant;

/** Payment view returned to clients. Repeated idempotent calls return this same shape. */
public record PaymentResponse(
        Long id,
        Long orderId,
        String idempotencyKey,
        long amountCents,
        PaymentStatus status,
        Instant createdAt) {

    public static PaymentResponse from(Payment payment) {
        return new PaymentResponse(
                payment.getId(),
                payment.getOrderId(),
                payment.getIdempotencyKey(),
                payment.getAmountCents(),
                payment.getStatus(),
                payment.getCreatedAt());
    }
}
