package com.shopflow.order;

import com.shopflow.common.exception.IllegalOrderStateTransitionException;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * Single source of truth for the order lifecycle.
 *
 * <p>Allowed transitions:
 * <pre>
 *   CREATED -> PAID       (successful payment)
 *   CREATED -> CANCELLED  (buyer or system cancels before paying)
 *   PAID    -> FULFILLED  (shipped)
 *   PAID    -> CANCELLED  (refund / cancel after payment)
 * </pre>
 *
 * <p>Every state change routes through {@link #assertCanTransition} so illegal
 * moves (for example paying an already-paid or cancelled order) are rejected in
 * exactly one place rather than being re-checked ad hoc across services.
 */
public final class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED.put(OrderStatus.CREATED, Set.of(OrderStatus.PAID, OrderStatus.CANCELLED));
        ALLOWED.put(OrderStatus.PAID, Set.of(OrderStatus.FULFILLED, OrderStatus.CANCELLED));
        ALLOWED.put(OrderStatus.FULFILLED, Set.of());
        ALLOWED.put(OrderStatus.CANCELLED, Set.of());
    }

    private OrderStateMachine() {
    }

    public static boolean canTransition(OrderStatus from, OrderStatus to) {
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    /**
     * @throws IllegalOrderStateTransitionException if {@code from -> to} is not allowed
     */
    public static void assertCanTransition(OrderStatus from, OrderStatus to) {
        if (!canTransition(from, to)) {
            throw new IllegalOrderStateTransitionException(
                    "Cannot transition order from " + from + " to " + to);
        }
    }
}
