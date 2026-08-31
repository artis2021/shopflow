package com.shopflow.common.exception;

/**
 * Thrown when an order requests more units than a product currently has in stock.
 * Maps to HTTP 409 Conflict. This is the guard that enforces the never-oversell
 * invariant at the application layer.
 */
public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String message) {
        super(message);
    }
}
