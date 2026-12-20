package com.freshbite.admin;

import java.util.List;
import java.util.Objects;

/**
 * One sales report for one range (F8; specs/005-sales-reports data-model.md "SalesReport"). Made
 * for one request and never stored.
 */
public record SalesReport(ReportRange range, List<DailySalesRow> days, DailySalesRow total,
        List<TopDishRow> topDishes, List<PaymentMethodRow> byMethod) {

    public SalesReport {
        Objects.requireNonNull(range, "range");
        Objects.requireNonNull(total, "total");
        days = List.copyOf(days);
        topDishes = List.copyOf(topDishes);
        byMethod = List.copyOf(byMethod);
    }

    /** No counted orders in the range: "No sales in this period." (FR-023). */
    public boolean empty() {
        return total.orders() == 0;
    }

    /** "1 Dec 2026 to 7 Dec 2026". */
    public String rangeText() {
        return DailySalesRow.dayText(range.from()) + " to " + DailySalesRow.dayText(range.to());
    }
}
