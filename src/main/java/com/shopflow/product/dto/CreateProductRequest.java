package com.shopflow.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;

/** Request body for creating a product. Money is expressed in integer cents. */
public record CreateProductRequest(
        @NotBlank String sku,
        @NotBlank String name,
        @PositiveOrZero(message = "priceCents must be zero or positive") long priceCents,
        @PositiveOrZero(message = "stock must be zero or positive") int stock) {
}
