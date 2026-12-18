package com.freshbite.payment;

/**
 * A payment session at the provider.
 *
 * @param sessionId   the provider's id (Stripe {@code cs_…}, practice page {@code sim_…}); stored on the order
 * @param redirectUrl where the customer pays: Stripe's hosted page or the practice page
 */
public record CheckoutSession(String sessionId, String redirectUrl) {
}
