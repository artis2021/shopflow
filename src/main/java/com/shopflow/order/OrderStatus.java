package com.shopflow.order;

/** Lifecycle states of an order. Allowed transitions live in {@link OrderStateMachine}. */
public enum OrderStatus {
    CREATED,
    PAID,
    FULFILLED,
    CANCELLED
}
