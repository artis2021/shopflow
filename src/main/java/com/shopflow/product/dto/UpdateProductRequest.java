package com.shopflow.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

/** Request body for updating a product's name, price, and stock. */
public record UpdateProductRequest(
        @NotBlank String name,
        @PositiveOrZero(message = "priceCents must be zero or positive") long priceCents,
        @PositiveOrZero(message = "stock must be zero or positive") int stock) {
}
