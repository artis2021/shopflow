package com.shopflow.payment;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default gateway that approves every charge. It stands in for a real processor
 * so the checkout flow is complete out of the box. Tests replace this bean with
 * a declining one to drive the saga compensation path.
 */
@Component
public class ApprovingPaymentGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(ApprovingPaymentGateway.class);

    @Override
    public void authorize(long amountCents, String reference) {
        log.debug("Authorized {} cents for reference {}", amountCents, reference);
    }
}
