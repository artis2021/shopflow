package com.shopflow.payment;

/**
 * Abstraction over an external payment processor. The checkout saga authorizes a
 * charge through this gateway; a failure here triggers the saga's compensating
 * actions. Keeping it an interface lets tests inject a failing gateway to
 * exercise the compensation path without a real processor.
 */
public interface PaymentGateway {

    /**
     * Authorizes a charge.
     *
     * @param amountCents amount to authorize, in integer cents
     * @param reference   idempotent reference for the charge (for example the order id)
     * @throws PaymentDeclinedException if the processor declines the charge
     */
    void authorize(long amountCents, String reference);
}
