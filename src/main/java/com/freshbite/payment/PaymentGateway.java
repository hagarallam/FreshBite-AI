package com.freshbite.payment;

import com.freshbite.order.CustomerOrder;

/**
 * The one door to the payment provider (research.md R2): Stripe Checkout, or the practice page
 * when no Stripe key is set. Every payment rule lives in {@link PaymentService}, so both follow the
 * same rules.
 */
public interface PaymentGateway {

    /**
     * Opens a payment session for the order's copied lines, in AED. Never sends the customer's
     * name, mobile or address (PRI-1).
     *
     * @param baseUrl this site's address, e.g. {@code http://localhost:8080}, for the return and
     *                cancel links
     * @throws PaymentUnavailableException when the provider cannot be reached
     */
    CheckoutSession createCheckout(CustomerOrder order, String baseUrl);

    /**
     * Asks the provider about a session. The only proof of payment (R-6).
     *
     * @throws PaymentUnavailableException when the provider cannot be reached
     */
    ProviderStatus status(String sessionId);

    /**
     * Stops a session so it can never be paid (FR-028, FR-040). Answers the final state: CLOSED,
     * or PAID when the payment was completed first.
     *
     * @throws PaymentUnavailableException when the provider cannot be reached
     */
    ProviderStatus expire(String sessionId);

    /** True for the practice page, which takes no real money (FR-032). */
    default boolean practice() {
        return false;
    }
}
