package com.freshbite.order;

/** How the customer pays (F3, F4; data-model.md "Enum: PaymentMethod"). */
public enum PaymentMethod {

    CASH("Cash on delivery"),
    CARD("Card");

    private final String displayName;

    PaymentMethod(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
