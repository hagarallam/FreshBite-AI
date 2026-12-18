package com.freshbite.payment;

/** What the payment provider says about a payment session (research.md R2). */
public enum ProviderStatus {
    /** The customer paid; the provider confirmed it. */
    PAID,
    /** Still waiting: the customer may still pay. */
    OPEN,
    /** Expired, cancelled or unknown: it can never be paid. */
    CLOSED
}
