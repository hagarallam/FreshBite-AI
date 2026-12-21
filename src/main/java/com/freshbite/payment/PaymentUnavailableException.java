package com.freshbite.payment;

/**
 * The payment provider could not be reached or answered with an error (FR-029). The message never
 * holds the key or provider data; it is for logs only, by order number.
 */
public class PaymentUnavailableException extends RuntimeException {

    public PaymentUnavailableException(String message) {
        super(message);
    }

    public PaymentUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
