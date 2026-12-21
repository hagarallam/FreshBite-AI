package com.freshbite.common;

/**
 * An order link that is malformed or names no order. Every such case gets the same 404 page with
 * "Order not found.", which never says whether an order exists (R-8, SEC-4, research.md R6).
 */
public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException() {
        super("Order not found");
    }
}
