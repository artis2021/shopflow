package com.shopflow.saga;

import com.shopflow.checkout.CheckoutRequest;
import com.shopflow.checkout.CheckoutResponse;
import com.shopflow.order.OrderService;
import com.shopflow.order.dto.CreateOrderRequest;
import com.shopflow.order.dto.OrderResponse;
import com.shopflow.payment.PaymentGateway;
import com.shopflow.payment.PaymentResponse;
import com.shopflow.payment.PaymentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Orchestrates checkout as an explicit local saga: reserve stock, charge
 * payment, then confirm the order. Each completed step pushes a compensating
 * action onto a stack; if any later step fails, the saga runs the compensations
 * in reverse (LIFO) to unwind committed work, then rethrows.
 *
 * <p>ShopFlow keeps this in-process rather than reaching for a distributed
 * transaction. Each step already commits its own local ACID transaction, so a
 * two-phase commit across them would add a coordinator and blocking locks for no
 * real gain here. The saga trades atomicity for eventual consistency through
 * compensation, which fits an operation that spans several aggregates.
 *
 * <p>Failure path guarantee: if payment fails after stock is reserved, the
 * release-stock compensation cancels the order and returns the units, so no
 * order is left PAID and no stock is lost.
 */
@Component
public class CheckoutSaga {

    private static final Logger log = LoggerFactory.getLogger(CheckoutSaga.class);

    private final OrderService orderService;
    private final PaymentService paymentService;
    private final PaymentGateway paymentGateway;

    public CheckoutSaga(OrderService orderService,
                        PaymentService paymentService,
                        PaymentGateway paymentGateway) {
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.paymentGateway = paymentGateway;
    }

    public CheckoutResponse checkout(CheckoutRequest request) {
        Deque<Compensation> compensations = new ArrayDeque<>();
        try {
            // Step 1: reserve stock by creating the order (status CREATED).
            OrderResponse order = orderService.createOrder(
                    new CreateOrderRequest(request.userId(), request.items()));
            compensations.push(new Compensation("release-stock",
                    () -> orderService.cancel(order.id())));

            // Step 2: authorize the charge, then record the payment. The order
            // stays CREATED so this can be voided independently if step 3 fails.
            paymentGateway.authorize(order.totalCents(), "order-" + order.id());
            PaymentResponse payment = paymentService.recordPayment(
                    order.id(), request.idempotencyKey(), order.totalCents());
            compensations.push(new Compensation("void-payment",
                    () -> paymentService.voidPayment(payment.id())));

            // Step 3: confirm the order (CREATED -> PAID).
            OrderResponse confirmed = orderService.confirmPaid(order.id());

            return new CheckoutResponse(
                    confirmed.id(), confirmed.status(), confirmed.totalCents(),
                    payment.id(), payment.status());
        } catch (RuntimeException failure) {
            log.warn("Checkout failed after {} step(s); compensating", compensations.size(), failure);
            runCompensations(compensations);
            throw failure;
        }
    }

    /** Runs compensations in reverse order, best-effort, so one failure does not strand the rest. */
    private void runCompensations(Deque<Compensation> compensations) {
        while (!compensations.isEmpty()) {
            Compensation compensation = compensations.pop();
            try {
                compensation.action().run();
                log.info("Compensation '{}' completed", compensation.name());
            } catch (RuntimeException ex) {
                log.error("Compensation '{}' failed; continuing with remaining compensations",
                        compensation.name(), ex);
            }
        }
    }

    private record Compensation(String name, Runnable action) {
    }
}
