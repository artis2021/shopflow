package com.shopflow.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

/** Request to create an order for a user with one or more line items. */
public record CreateOrderRequest(
        @NotNull Long userId,
        @NotEmpty @Valid List<Item> items) {

    /** A requested product and quantity. */
    public record Item(
            @NotNull Long productId,
            @Positive int quantity) {
    }
}
