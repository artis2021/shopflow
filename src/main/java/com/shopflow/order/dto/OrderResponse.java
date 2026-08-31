package com.shopflow.order.dto;

import com.shopflow.order.OrderStatus;

import java.time.Instant;
import java.util.List;

/** Order view returned to clients. */
public record OrderResponse(
        Long id,
        Long userId,
        OrderStatus status,
        long totalCents,
        Instant createdAt,
        List<Item> items) {

    public record Item(
            Long productId,
            int quantity,
            long unitPriceCents,
            long lineTotalCents) {
    }
}
