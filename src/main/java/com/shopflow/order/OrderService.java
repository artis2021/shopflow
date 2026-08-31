package com.shopflow.order;

import com.shopflow.common.OptimisticRetry;
import com.shopflow.common.exception.InsufficientStockException;
import com.shopflow.common.exception.ResourceNotFoundException;
import com.shopflow.metrics.ShopFlowMetrics;
import com.shopflow.order.dto.CreateOrderRequest;
import com.shopflow.order.dto.OrderResponse;
import com.shopflow.order.dto.PayOrderRequest;
import com.shopflow.outbox.OutboxEventType;
import com.shopflow.outbox.OutboxWriter;
import com.shopflow.payment.PaymentResponse;
import com.shopflow.payment.PaymentService;
import com.shopflow.product.Product;
import com.shopflow.product.ProductRepository;
import com.shopflow.product.ProductService;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Orchestrates the order lifecycle: reservation, payment, cancellation, and
 * fulfillment.
 *
 * <p>Stock-touching operations run inside {@link OptimisticRetry}. The retry loop
 * lives outside the transaction boundary (it calls the transactional methods
 * through the Spring proxy {@code self}) so an optimistic lock conflict surfaces
 * at commit, gets caught, and the whole unit of work runs again against fresh
 * state. Non-conflict failures such as {@link InsufficientStockException} are not
 * retried; they propagate straight to the caller as a 409.
 *
 * <p>Each state change also writes an outbox event in the same transaction, so a
 * lifecycle event is recorded exactly when, and only when, the change commits.
 */
@Service
public class OrderService {

    // Every optimistic conflict means a competing transaction actually committed a
    // stock change, so the retries a reserving thread needs are bounded by how many
    // units get taken while it races, not by an arbitrary constant. We keep a
    // generous bounded budget so heavy but finite contention (many buyers, small
    // stock) resolves cleanly into either a reservation or a 409, while still
    // capping work so a pathological hot row cannot spin without end.
    private static final int MAX_ATTEMPTS = 20;
    private static final long BASE_BACKOFF_MILLIS = 10;

    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final ProductService productService;
    private final PaymentService paymentService;
    private final OutboxWriter outboxWriter;
    private final ShopFlowMetrics metrics;
    private final OrderService self;

    public OrderService(OrderRepository orderRepository,
                        ProductRepository productRepository,
                        ProductService productService,
                        PaymentService paymentService,
                        OutboxWriter outboxWriter,
                        ShopFlowMetrics metrics,
                        @Lazy OrderService self) {
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.productService = productService;
        this.paymentService = paymentService;
        this.outboxWriter = outboxWriter;
        this.metrics = metrics;
        this.self = self;
    }

    // ----- Create + reserve stock -------------------------------------------

    public OrderResponse createOrder(CreateOrderRequest request) {
        OrderResponse response = OptimisticRetry.execute(
                MAX_ATTEMPTS, BASE_BACKOFF_MILLIS, metrics::incOptimisticRetries,
                () -> self.reserveAndCreate(request));
        // Invalidate caches only after the reservation has committed.
        response.items().forEach(item -> productService.evict(item.productId()));
        metrics.incOrdersCreated();
        return response;
    }

    @Transactional
    public OrderResponse reserveAndCreate(CreateOrderRequest request) {
        Order order = new Order(request.userId());
        for (CreateOrderRequest.Item requested : request.items()) {
            Product product = productRepository.findById(requested.productId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product " + requested.productId() + " not found"));

            // Never oversell: reject before decrementing. The @Version check on
            // save is the concurrency backstop if a racing order got here first.
            if (!product.hasStock(requested.quantity())) {
                metrics.incOversellRejections();
                throw new InsufficientStockException(
                        "Product " + product.getId() + " has " + product.getStock()
                                + " in stock, requested " + requested.quantity());
            }
            product.decrementStock(requested.quantity());
            productRepository.save(product);

            order.addItem(new OrderItem(product.getId(), requested.quantity(), product.getPriceCents()));
        }
        Order saved = orderRepository.save(order);
        outboxWriter.recordOrderEvent(OutboxEventType.ORDER_CREATED, saved.getId(),
                Map.of("orderId", saved.getId(), "userId", saved.getUserId(), "totalCents", saved.getTotalCents()));
        return OrderMapper.toResponse(saved);
    }

    // ----- Pay ---------------------------------------------------------------

    public PaymentResponse pay(Long orderId, String idempotencyKey, PayOrderRequest request) {
        return paymentService.pay(orderId, idempotencyKey, request.amountCents());
    }

    /** Saga confirm step: transition a CREATED order to PAID and emit OrderPaid. */
    public OrderResponse confirmPaid(Long orderId) {
        return OptimisticRetry.execute(
                MAX_ATTEMPTS, BASE_BACKOFF_MILLIS, metrics::incOptimisticRetries,
                () -> self.confirmPaidTx(orderId));
    }

    @Transactional
    public OrderResponse confirmPaidTx(Long orderId) {
        Order order = load(orderId);
        order.transitionTo(OrderStatus.PAID);
        outboxWriter.recordOrderEvent(OutboxEventType.ORDER_PAID, orderId,
                Map.of("orderId", orderId, "totalCents", order.getTotalCents()));
        return OrderMapper.toResponse(orderRepository.save(order));
    }

    // ----- Cancel + restore stock -------------------------------------------

    public OrderResponse cancel(Long orderId) {
        OrderResponse response = OptimisticRetry.execute(
                MAX_ATTEMPTS, BASE_BACKOFF_MILLIS, metrics::incOptimisticRetries,
                () -> self.cancelAndRestore(orderId));
        response.items().forEach(item -> productService.evict(item.productId()));
        return response;
    }

    @Transactional
    public OrderResponse cancelAndRestore(Long orderId) {
        Order order = load(orderId);
        order.transitionTo(OrderStatus.CANCELLED);
        for (OrderItem item : order.getItems()) {
            Product product = productRepository.findById(item.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product " + item.getProductId() + " not found"));
            product.incrementStock(item.getQuantity());
            productRepository.save(product);
        }
        outboxWriter.recordOrderEvent(OutboxEventType.ORDER_CANCELLED, orderId,
                Map.of("orderId", orderId));
        return OrderMapper.toResponse(orderRepository.save(order));
    }

    // ----- Fulfill -----------------------------------------------------------

    public OrderResponse fulfill(Long orderId) {
        return OptimisticRetry.execute(
                MAX_ATTEMPTS, BASE_BACKOFF_MILLIS, metrics::incOptimisticRetries,
                () -> self.fulfillOrder(orderId));
    }

    @Transactional
    public OrderResponse fulfillOrder(Long orderId) {
        Order order = load(orderId);
        order.transitionTo(OrderStatus.FULFILLED);
        return OrderMapper.toResponse(orderRepository.save(order));
    }

    // ----- Read --------------------------------------------------------------

    @Transactional(readOnly = true)
    public OrderResponse getById(Long orderId) {
        return OrderMapper.toResponse(load(orderId));
    }

    private Order load(Long orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order " + orderId + " not found"));
    }
}
