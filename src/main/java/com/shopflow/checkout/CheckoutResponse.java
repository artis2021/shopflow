package com.shopflow.checkout;

import com.shopflow.order.OrderStatus;
import com.shopflow.payment.PaymentStatus;

/** Result of a successful checkout saga. */
public record CheckoutResponse(
        Long orderId,
        OrderStatus orderStatus,
        long totalCents,
        Long paymentId,
        PaymentStatus paymentStatus) {
}
