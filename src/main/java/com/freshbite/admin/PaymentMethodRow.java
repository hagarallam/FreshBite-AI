package com.freshbite.admin;

import java.math.BigDecimal;

import com.freshbite.common.AedFormat;
import com.freshbite.order.PaymentMethod;

/**
 * Cash or card: counted orders and their revenue (F8 FR-021, FR-022; specs/005-sales-reports
 * data-model.md "PaymentMethodRow").
 */
public record PaymentMethodRow(PaymentMethod method, long orders, BigDecimal revenue) {

    /** "Cash" or "Card" (contracts/report-routes.md screen text). */
    public String label() {
        return method == PaymentMethod.CASH ? "Cash" : "Card";
    }

    public String revenueText() {
        return AedFormat.format(revenue);
    }
}
