package com.shopflow.outbox;

/** Names of the order lifecycle events recorded in the outbox. */
public final class OutboxEventType {

    public static final String ORDER_CREATED = "OrderCreated";
    public static final String ORDER_PAID = "OrderPaid";
    public static final String ORDER_CANCELLED = "OrderCancelled";

    public static final String AGGREGATE_ORDER = "Order";

    private OutboxEventType() {
    }
}
