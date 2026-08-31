package com.shopflow.payment;

import com.shopflow.common.exception.PaymentAmountMismatchException;
import com.shopflow.common.exception.ResourceNotFoundException;
import com.shopflow.metrics.ShopFlowMetrics;
import com.shopflow.order.Order;
import com.shopflow.order.OrderRepository;
import com.shopflow.order.OrderStatus;
import com.shopflow.outbox.OutboxEventType;
import com.shopflow.outbox.OutboxWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * Handles idempotent order payment and the payment steps of the checkout saga.
 *
 * <p>The never-double-charge invariant rests on the UNIQUE constraint on
 * {@code payments.idempotency_key}. The flow is:
 * <ol>
 *   <li>Fast path: if a payment already exists for the key, return it unchanged.
 *       That existing row is the idempotency response store, so an identical
 *       replay returns an identical body.</li>
 *   <li>Otherwise attempt to insert a new payment inside a transaction.</li>
 *   <li>If a concurrent request with the same key already inserted first, the
 *       INSERT hits the unique constraint and the transaction rolls back. The
 *       orchestrator then reads and returns the winner's payment.</li>
 * </ol>
 * The result: for a given key the customer is charged exactly once and every
 * caller sees the same payment, even under concurrency.
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final OutboxWriter outboxWriter;
    private final ShopFlowMetrics metrics;
    private final PaymentService self;

    public PaymentService(PaymentRepository paymentRepository,
                          OrderRepository orderRepository,
                          OutboxWriter outboxWriter,
                          ShopFlowMetrics metrics,
                          @Lazy PaymentService self) {
        this.paymentRepository = paymentRepository;
        this.orderRepository = orderRepository;
        this.outboxWriter = outboxWriter;
        this.metrics = metrics;
        // Self-reference to the Spring proxy so the inner transaction commits (and
        // thus surfaces any unique-constraint violation) inside the try/catch below.
        this.self = self;
    }

    /** Endpoint payment: idempotently record a payment and confirm the order PAID. */
    public PaymentResponse pay(Long orderId, String idempotencyKey, long amountCents) {
        return idempotent(idempotencyKey,
                () -> self.recordPaymentAndConfirm(orderId, idempotencyKey, amountCents));
    }

    /**
     * Saga payment step: idempotently record a payment without changing order
     * status. The saga confirms the order in a separate step so a later failure
     * can be compensated independently.
     */
    public PaymentResponse recordPayment(Long orderId, String idempotencyKey, long amountCents) {
        return idempotent(idempotencyKey,
                () -> self.insertPayment(orderId, idempotencyKey, amountCents));
    }

    /** Saga compensation: reverse a previously recorded payment. */
    @Transactional
    public void voidPayment(Long paymentId) {
        paymentRepository.findById(paymentId).ifPresent(payment -> {
            payment.markVoided();
            paymentRepository.save(payment);
            log.info("Voided payment {} as a saga compensation", paymentId);
        });
    }

    // ----- internals ---------------------------------------------------------

    private PaymentResponse idempotent(String idempotencyKey, java.util.function.Supplier<PaymentResponse> insert) {
        return paymentRepository.findByIdempotencyKey(idempotencyKey)
                .map(existing -> {
                    metrics.incPaymentIdempotencyHits();
                    return PaymentResponse.from(existing);
                })
                .orElseGet(() -> {
                    try {
                        return insert.get();
                    } catch (DataIntegrityViolationException duplicateKey) {
                        // A concurrent request with the same key won the INSERT race.
                        metrics.incPaymentIdempotencyHits();
                        log.debug("Idempotency-Key {} used concurrently; returning stored result", idempotencyKey);
                        return paymentRepository.findByIdempotencyKey(idempotencyKey)
                                .map(PaymentResponse::from)
                                .orElseThrow(() -> duplicateKey);
                    }
                });
    }

    @Transactional
    public PaymentResponse recordPaymentAndConfirm(Long orderId, String idempotencyKey, long amountCents) {
        Order order = loadAndCheck(orderId, amountCents);
        // Insert first: the UNIQUE idempotency key is the concurrency gate. A losing
        // concurrent request with the same key fails here (dup key, rolled back and
        // returned as the winner's result) before it can touch the order, so only
        // the single winner runs the guarded CREATED -> PAID transition. Doing the
        // transition first would let a late duplicate hit the PAID -> PAID guard.
        Payment payment = insertRow(orderId, idempotencyKey, amountCents);
        order.transitionTo(OrderStatus.PAID);
        orderRepository.save(order);
        outboxWriter.recordOrderEvent(OutboxEventType.ORDER_PAID, orderId,
                Map.of("orderId", orderId, "amountCents", amountCents));
        return PaymentResponse.from(payment);
    }

    @Transactional
    public PaymentResponse insertPayment(Long orderId, String idempotencyKey, long amountCents) {
        loadAndCheck(orderId, amountCents);
        return PaymentResponse.from(insertRow(orderId, idempotencyKey, amountCents));
    }

    private Order loadAndCheck(Long orderId, long amountCents) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order " + orderId + " not found"));
        if (amountCents != order.getTotalCents()) {
            throw new PaymentAmountMismatchException(
                    "Payment amount " + amountCents + " does not match order total " + order.getTotalCents());
        }
        return order;
    }

    private Payment insertRow(Long orderId, String idempotencyKey, long amountCents) {
        // saveAndFlush forces the INSERT now so a duplicate key surfaces inside
        // this transaction rather than silently at commit.
        return paymentRepository.saveAndFlush(
                new Payment(orderId, idempotencyKey, amountCents, PaymentStatus.SUCCEEDED));
    }
}
