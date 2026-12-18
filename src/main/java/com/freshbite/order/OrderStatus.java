package com.freshbite.order;

/**
 * Where an order is (R-3, R-6). The code is stored and shown to staff (F5); customers see only the
 * plain label (FR-019a, data-model.md "Enum: OrderStatus").
 */
public enum OrderStatus {

    AWAITING_PAYMENT("Waiting for payment"),
    NEW("Received"),
    PREPARING("Being prepared"),
    OUT_FOR_DELIVERY("On the way"),
    DELIVERED("Delivered"),
    CANCELLED("Cancelled");

    private final String customerLabel;

    OrderStatus(String customerLabel) {
        this.customerLabel = customerLabel;
    }

    /** The plain label customers see, e.g. "Received" for NEW. */
    public String customerLabel() {
        return customerLabel;
    }

    /**
     * The changes this feature makes (data-model.md "State transitions"): a card order waiting for
     * payment becomes NEW once paid, or CANCELLED. The staff changes of R-3 come with F5.
     */
    public boolean canMoveTo(OrderStatus next) {
        return this == AWAITING_PAYMENT && (next == NEW || next == CANCELLED);
    }
}
