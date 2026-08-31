package com.shopflow.order;

import com.shopflow.order.dto.OrderResponse;

/** Hand-written mapper from {@link Order} entities to response DTOs. */
public final class OrderMapper {

    private OrderMapper() {
    }

    public static OrderResponse toResponse(Order order) {
        var items = order.getItems().stream()
                .map(i -> new OrderResponse.Item(
                        i.getProductId(),
                        i.getQuantity(),
                        i.getUnitPriceCents(),
                        i.getLineTotalCents()))
                .toList();
        return new OrderResponse(
                order.getId(),
                order.getUserId(),
                order.getStatus(),
                order.getTotalCents(),
                order.getCreatedAt(),
                items);
    }
}
