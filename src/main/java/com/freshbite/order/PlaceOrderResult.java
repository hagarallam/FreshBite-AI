package com.freshbite.order;

/** What happened when the customer pressed "Place order". */
public sealed interface PlaceOrderResult {

    /**
     * The order exists. {@code redirect} is where the visitor goes next: the confirmation page for
     * cash, the payment page for card ({@code awaitingPayment}).
     */
    record Placed(String publicId, String orderNumber, String redirect, boolean awaitingPayment)
            implements PlaceOrderResult {
    }

    /** Nothing was created and no stock changed; {@code errors} says why (exact messages). */
    record Refused(CheckoutErrors errors) implements PlaceOrderResult {
    }

    /** Card chosen, but the payment provider cannot be reached: nothing was created (FR-029). */
    record CardUnavailable(String message) implements PlaceOrderResult {
    }

    /**
     * No customer account: not logged in, or the account no longer exists. Nothing was locked or
     * written, and the cart is unchanged (US4, C-4; data-model.md {@code PlaceOrderResult.LoginRequired}).
     */
    record LoginRequired() implements PlaceOrderResult {
    }
}
