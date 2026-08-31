package com.shopflow.payment;

/** Outcome of a payment attempt. */
public enum PaymentStatus {
    SUCCEEDED,
    FAILED,
    /** Reversed by a saga compensation after a later checkout step failed. */
    VOIDED
}
