package com.shopflow.common.exception;

/**
 * Thrown when the caller attempts an order lifecycle transition that the state
 * machine does not allow (for example paying an already-paid order). Maps to
 * HTTP 409 Conflict.
 */
public class IllegalOrderStateTransitionException extends RuntimeException {

    public IllegalOrderStateTransitionException(String message) {
        super(message);
    }
}
