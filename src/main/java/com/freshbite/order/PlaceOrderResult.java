package com.freshbite.order;

/** What happened when the visitor pressed "Place order". */
public sealed interface PlaceOrderResult {

    /**
     * The order exists. {@code redirect} is where the visitor goes next: the confirmation page for
     * cash, the payment page for card.
     */
    record Placed(String publicId, String orderNumber, String redirect) implements PlaceOrderResult {
    }

    /** Nothing was created and no stock changed; {@code errors} says why (exact messages). */
    record Refused(CheckoutErrors errors) implements PlaceOrderResult {
    }
}
