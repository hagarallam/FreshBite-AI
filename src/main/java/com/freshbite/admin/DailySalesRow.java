package com.freshbite.admin;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.freshbite.common.AedFormat;

/**
 * One day of the daily sales table, or the Total row when {@code date} is null (F8 FR-013 to
 * FR-016; specs/005-sales-reports data-model.md "DailySalesRow").
 */
public record DailySalesRow(LocalDate date, long orders, BigDecimal revenue, BigDecimal average) {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    /** "1 Dec 2026"; empty for the Total row. */
    public String dateText() {
        return date == null ? "" : DAY.format(date);
    }

    public String revenueText() {
        return AedFormat.format(revenue);
    }

    public String averageText() {
        return AedFormat.format(average);
    }

    static String dayText(LocalDate date) {
        return DAY.format(date);
    }
}
