package com.freshbite.order;

/**
 * The checked delivery details, ready to store: name and address without spaces before and after,
 * mobile in the international form (FR-005 to FR-008).
 */
public record CheckoutDetails(String name, String mobile, String address, PaymentMethod paymentMethod) {
}
