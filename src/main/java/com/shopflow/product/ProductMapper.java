package com.shopflow.product;

import com.shopflow.product.dto.CreateProductRequest;
import com.shopflow.product.dto.ProductResponse;

/** Hand-written mapper between {@link Product} entities and their DTOs. */
public final class ProductMapper {

    private ProductMapper() {
    }

    public static Product toEntity(CreateProductRequest request) {
        return new Product(request.sku(), request.name(), request.priceCents(), request.stock());
    }

    public static ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getPriceCents(),
                product.getStock(),
                product.getVersion());
    }
}
