package com.shopflow.payment;

import com.shopflow.AbstractIntegrationTest;
import com.shopflow.order.OrderService;
import com.shopflow.order.OrderStatus;
import com.shopflow.order.dto.CreateOrderRequest;
import com.shopflow.order.dto.OrderResponse;
import com.shopflow.product.Product;
import com.shopflow.product.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The second invariant: one Idempotency-Key charges a customer exactly once,
 * even when the request is repeated or arrives concurrently.
 */
class IdempotentPaymentIT extends AbstractIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private ProductRepository productRepository;

    @Test
    void repeatedKeyChargesOnceAndReturnsSameResult() {
        OrderResponse order = createOrder();
        String key = "idem-seq-" + System.nanoTime();

        PaymentResponse first = paymentService.pay(order.id(), key, order.totalCents());
        PaymentResponse second = paymentService.pay(order.id(), key, order.totalCents());

        // Same payment returned, identical body, and exactly one row persisted.
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second).isEqualTo(first);
        assertThat(paymentRepository.findByIdempotencyKey(key)).isPresent();
        assertThat(countPaymentsForOrder(order.id())).isEqualTo(1);
    }

    @Test
    void concurrentSameKeyChargesOnce() throws Exception {
        OrderResponse order = createOrder();
        String key = "idem-conc-" + System.nanoTime();
        int concurrency = 20;

        Set<Long> paymentIds = ConcurrentHashMap.newKeySet();
        List<Callable<Void>> tasks = java.util.stream.IntStream.range(0, concurrency)
                .<Callable<Void>>mapToObj(i -> () -> {
                    paymentIds.add(paymentService.pay(order.id(), key, order.totalCents()).id());
                    return null;
                })
                .toList();

        try (ExecutorService pool = Executors.newFixedThreadPool(concurrency)) {
            for (Future<Void> future : pool.invokeAll(tasks)) {
                future.get();
            }
        }

        // Every caller saw the same single payment, and only one row exists.
        assertThat(paymentIds).hasSize(1);
        assertThat(countPaymentsForOrder(order.id())).isEqualTo(1);

        OrderResponse afterPay = orderService.getById(order.id());
        assertThat(afterPay.status()).isEqualTo(OrderStatus.PAID);
    }

    private OrderResponse createOrder() {
        Product product = productRepository.save(
                new Product("SKU-PAY-" + System.nanoTime(), "Payable Product", 2500L, 10));
        return orderService.createOrder(new CreateOrderRequest(
                7L, List.of(new CreateOrderRequest.Item(product.getId(), 2))));
    }

    private long countPaymentsForOrder(Long orderId) {
        return paymentRepository.findAll().stream()
                .filter(p -> p.getOrderId().equals(orderId))
                .count();
    }
}
