package com.freshbite.order;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * A payment method other than "CASH" or "CARD". The page always has one selected, so only an edited
 * request gets here: friendly 400 page, nothing created (research.md R8).
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidPaymentMethodException extends RuntimeException {

    public InvalidPaymentMethodException() {
        super("Unknown payment method");
    }
}
