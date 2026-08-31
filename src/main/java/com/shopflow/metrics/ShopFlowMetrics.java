package com.shopflow.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Domain counters exported to Prometheus via /actuator/prometheus. Each counter
 * names a business event so dashboards read in domain terms rather than HTTP
 * status codes.
 */
@Component
public class ShopFlowMetrics {

    private final Counter ordersCreated;
    private final Counter oversellRejections;
    private final Counter optimisticRetries;
    private final Counter paymentIdempotencyHits;
    private final Counter cacheStampedeSuppressed;

    public ShopFlowMetrics(MeterRegistry registry) {
        this.ordersCreated = Counter.builder("shopflow.orders.created")
                .description("Orders successfully created with stock reserved")
                .register(registry);
        this.oversellRejections = Counter.builder("shopflow.oversell.rejections")
                .description("Order attempts rejected because stock was insufficient")
                .register(registry);
        this.optimisticRetries = Counter.builder("shopflow.optimistic.retries")
                .description("Optimistic-lock conflicts that triggered a retry")
                .register(registry);
        this.paymentIdempotencyHits = Counter.builder("shopflow.payment.idempotency.hits")
                .description("Payment requests served from an existing idempotency key")
                .register(registry);
        this.cacheStampedeSuppressed = Counter.builder("shopflow.cache.stampede.suppressed")
                .description("Concurrent product cache misses that waited on a single in-flight load")
                .register(registry);
    }

    public void incOrdersCreated() {
        ordersCreated.increment();
    }

    public void incOversellRejections() {
        oversellRejections.increment();
    }

    public void incOptimisticRetries() {
        optimisticRetries.increment();
    }

    public void incPaymentIdempotencyHits() {
        paymentIdempotencyHits.increment();
    }

    public void incCacheStampedeSuppressed() {
        cacheStampedeSuppressed.increment();
    }
}
