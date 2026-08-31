package com.shopflow.order;

import com.shopflow.AbstractIntegrationTest;
import com.shopflow.common.exception.InsufficientStockException;
import com.shopflow.order.dto.CreateOrderRequest;
import com.shopflow.product.Product;
import com.shopflow.product.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The headline invariant: under a burst of concurrent orders, ShopFlow sells
 * exactly the available stock and never a unit more.
 */
class NoOversellConcurrencyIT extends AbstractIntegrationTest {

    private static final int CONCURRENT_REQUESTS = 50;

    @Autowired
    private OrderService orderService;

    @Autowired
    private ProductRepository productRepository;

    @ParameterizedTest(name = "stock={0}: exactly {0} orders succeed, stock ends at 0")
    @ValueSource(ints = {1, 5})
    void neverOversellsUnderConcurrency(int initialStock) throws Exception {
        Product product = productRepository.save(
                new Product("SKU-RACE-" + initialStock + "-" + System.nanoTime(),
                        "Race Product", 1000L, initialStock));
        Long productId = product.getId();

        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        List<Callable<Void>> tasks = buildOneUnitOrderTasks(productId, succeeded, rejected);

        try (ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_REQUESTS)) {
            List<Future<Void>> futures = pool.invokeAll(tasks);
            for (Future<Void> future : futures) {
                future.get(); // surface any unexpected exception
            }
        }

        // Exactly the available stock is sold; the rest are cleanly rejected.
        assertThat(succeeded.get()).isEqualTo(initialStock);
        assertThat(rejected.get()).isEqualTo(CONCURRENT_REQUESTS - initialStock);

        // The invariant: stock is never negative and lands exactly at zero.
        int finalStock = productRepository.findById(productId).orElseThrow().getStock();
        assertThat(finalStock).isZero();
    }

    private List<Callable<Void>> buildOneUnitOrderTasks(
            Long productId, AtomicInteger succeeded, AtomicInteger rejected) {
        CreateOrderRequest request = new CreateOrderRequest(
                1L, List.of(new CreateOrderRequest.Item(productId, 1)));
        return java.util.stream.IntStream.range(0, CONCURRENT_REQUESTS)
                .<Callable<Void>>mapToObj(i -> () -> {
                    try {
                        orderService.createOrder(request);
                        succeeded.incrementAndGet();
                    } catch (InsufficientStockException expected) {
                        rejected.incrementAndGet();
                    }
                    return null;
                })
                .toList();
    }
}
