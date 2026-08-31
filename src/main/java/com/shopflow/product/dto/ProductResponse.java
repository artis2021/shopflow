package com.shopflow.product.dto;

/** Product view returned to clients and cached in Redis. */
public record ProductResponse(
        Long id,
        String sku,
        String name,
        long priceCents,
        int stock,
        long version) {
}
