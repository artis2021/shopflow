package com.shopflow.product;

import com.shopflow.AbstractIntegrationTest;
import com.shopflow.product.dto.ProductResponse;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.SpyBean;

import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Verifies single-flight stampede protection: when many readers miss the cache
 * for the same product at once, only one of them hits the database.
 */
class CacheStampedeIT extends AbstractIntegrationTest {

    private static final int CONCURRENCY = 30;

    @Autowired
    private ProductService productService;

    @SpyBean
    private ProductRepository productRepository;

    @Test
    void concurrentCacheMissesTriggerASingleDatabaseLoad() throws Exception {
        // Save directly so the cache is not populated, then make sure it is empty.
        Product product = productRepository.save(
                new Product("SKU-STAMPEDE-" + System.nanoTime(), "Stampede Product", 999L, 5));
        Long id = product.getId();
        productService.evict(id);

        // Count only the loads triggered by the concurrent burst below.
        Mockito.clearInvocations(productRepository);

        CyclicBarrier startLine = new CyclicBarrier(CONCURRENCY);
        Set<Long> seenIds = ConcurrentHashMap.newKeySet();
        List<Callable<Void>> tasks = java.util.stream.IntStream.range(0, CONCURRENCY)
                .<Callable<Void>>mapToObj(i -> () -> {
                    startLine.await(); // release all threads together to force a stampede
                    ProductResponse response = productService.getById(id);
                    seenIds.add(response.id());
                    return null;
                })
                .toList();

        try (ExecutorService pool = Executors.newFixedThreadPool(CONCURRENCY)) {
            for (Future<Void> future : pool.invokeAll(tasks)) {
                future.get();
            }
        }

        // Every thread got the product, but the DB loader ran exactly once.
        assertThat(seenIds).containsExactly(id);
        Mockito.verify(productRepository, Mockito.times(1)).findById(id);
    }
}
