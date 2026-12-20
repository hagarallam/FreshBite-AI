package com.freshbite.admin;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Component;

/**
 * Writes the two F8 CSV files (FR-024 to FR-028; specs/005-sales-reports research.md R5,
 * contracts/report-routes.md "CSV files"): UTF-8 with a BOM, CRLF line endings, RFC 4180 quoting,
 * plain numbers, and text that a spreadsheet could run as a formula made harmless. It only formats:
 * the figures come from {@link SalesReportService}. No personal data is ever passed in.
 */
@Component
public class SalesCsvWriter {

    static final String DAILY_HEADER = "Date,Orders,Revenue (AED),Average order value (AED)";
    static final String TOP_DISHES_HEADER = "Rank,Dish,Quantity sold,Revenue (AED)";
    private static final String BOM = "\uFEFF";
    private static final String CRLF = "\r\n";

    /** One row per day of the range, zeros included, and no Total row (FR-016, FR-025). */
    public byte[] dailySales(SalesReport report) {
        StringBuilder csv = new StringBuilder(BOM).append(DAILY_HEADER).append(CRLF);
        for (DailySalesRow day : report.days()) {
            csv.append(day.date()).append(',')
                    .append(day.orders()).append(',')
                    .append(number(day.revenue())).append(',')
                    .append(number(day.average())).append(CRLF);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** The top dishes, in the page's order. */
    public byte[] topDishes(SalesReport report) {
        StringBuilder csv = new StringBuilder(BOM).append(TOP_DISHES_HEADER).append(CRLF);
        for (TopDishRow dish : report.topDishes()) {
            csv.append(dish.rank()).append(',')
                    .append(text(dish.name())).append(',')
                    .append(dish.quantity()).append(',')
                    .append(number(dish.revenue())).append(CRLF);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    public String dailyFileName(ReportRange range) {
        return "freshbite-daily-sales-" + range.from() + "-to-" + range.to() + ".csv";
    }

    public String topDishesFileName(ReportRange range) {
        return "freshbite-top-dishes-" + range.from() + "-to-" + range.to() + ".csv";
    }

    /** 5670.00: two decimals, no currency, no thousands separator. */
    private static String number(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /**
     * A text cell: a leading {@code '} when a spreadsheet would treat the text as a formula (FR-027),
     * then quotes when it holds a comma, a quote or a line break, with quotes doubled (RFC 4180).
     */
    static String text(String value) {
        String safe = value;
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            safe = "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}
