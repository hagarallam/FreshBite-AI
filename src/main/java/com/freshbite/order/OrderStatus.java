package com.freshbite.order;

import java.util.Locale;
import java.util.Optional;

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
     * Every allowed change (R-3, R-4, data-model.md "Enum: OrderStatus"): a card order waiting for
     * payment becomes NEW once paid, or CANCELLED (F4); staff move an order one step along
     * NEW -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED, or cancel it before it is delivered (F5).
     * Nothing leaves DELIVERED or CANCELLED.
     */
    public boolean canMoveTo(OrderStatus next) {
        return switch (this) {
            case AWAITING_PAYMENT -> next == NEW || next == CANCELLED;
            case NEW -> next == PREPARING || next == CANCELLED;
            case PREPARING -> next == OUT_FOR_DELIVERY || next == CANCELLED;
            case OUT_FOR_DELIVERY -> next == DELIVERED || next == CANCELLED;
            case DELIVERED, CANCELLED -> false;
        };
    }

    /** The one step staff can take from here (F5); none while waiting for payment or at the end. */
    public Optional<OrderStatus> staffNext() {
        return switch (this) {
            case NEW -> Optional.of(PREPARING);
            case PREPARING -> Optional.of(OUT_FOR_DELIVERY);
            case OUT_FOR_DELIVERY -> Optional.of(DELIVERED);
            case AWAITING_PAYMENT, DELIVERED, CANCELLED -> Optional.empty();
        };
    }

    /** Staff can cancel an order that is in the kitchen's hands and not yet delivered (R-4). */
    public boolean staffCanCancel() {
        return this == NEW || this == PREPARING || this == OUT_FOR_DELIVERY;
    }

    /** The staff button that moves an order to this status: "Preparing", "Out for delivery", "Delivered". */
    public String staffActionLabel() {
        return switch (this) {
            case PREPARING -> "Preparing";
            case OUT_FOR_DELIVERY -> "Out for delivery";
            case DELIVERED -> "Delivered";
            case AWAITING_PAYMENT, NEW, CANCELLED -> name();
        };
    }

    /** The CSS class part of the status pill: "out-for-delivery" for OUT_FOR_DELIVERY. */
    public String cssClass() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
