package com.shopflow.payment;

/** Thrown by a {@link PaymentGateway} when the processor declines a charge. */
public class PaymentDeclinedException extends RuntimeException {

    public PaymentDeclinedException(String message) {
        super(message);
    }
}
