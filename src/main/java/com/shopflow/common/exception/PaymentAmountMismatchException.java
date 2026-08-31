package com.shopflow.common.exception;

/**
 * Thrown when a payment request amount does not match the order total.
 * Maps to HTTP 422 Unprocessable Entity.
 */
public class PaymentAmountMismatchException extends RuntimeException {

    public PaymentAmountMismatchException(String message) {
        super(message);
    }
}
