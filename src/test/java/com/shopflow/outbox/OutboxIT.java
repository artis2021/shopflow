package com.shopflow.outbox;

import com.shopflow.AbstractIntegrationTest;
import com.shopflow.order.OrderService;
import com.shopflow.order.dto.CreateOrderRequest;
import com.shopflow.order.dto.OrderResponse;
import com.shopflow.order.dto.PayOrderRequest;
import com.shopflow.product.Product;
import com.shopflow.product.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies the transactional outbox records exactly one event per order state
 * change: one OrderCreated, one OrderPaid, one OrderCancelled.
 */
class OutboxIT extends AbstractIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private OutboxRepository outboxRepository;

    @Test
    void eachStateChangeWritesExactlyOneOutboxEvent() {
        Product product = productRepository.save(
                new Product("SKU-OUTBOX-" + System.nanoTime(), "Outbox Product", 1000L, 10));

        OrderResponse order = orderService.createOrder(new CreateOrderRequest(
                42L, List.of(new CreateOrderRequest.Item(product.getId(), 2))));
        assertThat(outboxRepository.countByAggregateIdAndEventType(order.id(), OutboxEventType.ORDER_CREATED))
                .isEqualTo(1);

        orderService.pay(order.id(), "outbox-pay-" + System.nanoTime(), new PayOrderRequest(order.totalCents()));
        assertThat(outboxRepository.countByAggregateIdAndEventType(order.id(), OutboxEventType.ORDER_PAID))
                .isEqualTo(1);

        orderService.cancel(order.id());
        assertThat(outboxRepository.countByAggregateIdAndEventType(order.id(), OutboxEventType.ORDER_CANCELLED))
                .isEqualTo(1);
    }
}
