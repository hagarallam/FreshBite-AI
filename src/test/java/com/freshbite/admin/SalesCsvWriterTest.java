package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.freshbite.order.PaymentMethod;

/** The CSV files on their own (F8 FR-025 to FR-028; specs/005-sales-reports tasks.md T034). */
@DisplayName("The CSV files: layout, plain numbers, quoting and spreadsheet safety (F8)")
class SalesCsvWriterTest {

    private static final ReportRange RANGE = new ReportRange(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3));

    private final SalesCsvWriter writer = new SalesCsvWriter();

    private static BigDecimal aed(String amount) {
        return new BigDecimal(amount);
    }

    private static SalesReport report(List<TopDishRow> dishes) {
        List<DailySalesRow> days = List.of(
                new DailySalesRow(LocalDate.of(2026, 12, 1), 6, aed("5670.00"), aed("945.00")),
                new DailySalesRow(LocalDate.of(2026, 12, 2), 0, aed("0.00"), aed("0.00")),
                new DailySalesRow(LocalDate.of(2026, 12, 3), 3, aed("100.00"), aed("33.33")));
        DailySalesRow total = new DailySalesRow(null, 9, aed("5770.00"), aed("641.11"));
        return new SalesReport(RANGE, days, total, dishes,
                List.of(new PaymentMethodRow(PaymentMethod.CASH, 9, aed("5770.00")),
                        new PaymentMethodRow(PaymentMethod.CARD, 0, aed("0.00"))));
    }

    private static String text(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("The daily file starts with a BOM and the header, then one row per day with CRLF and no Total row")
    void dailyLayout() {
        String csv = text(writer.dailySales(report(List.of())));

        assertThat(csv).isEqualTo("\uFEFF"
                + "Date,Orders,Revenue (AED),Average order value (AED)\r\n"
                + "2026-12-01,6,5670.00,945.00\r\n"
                + "2026-12-02,0,0.00,0.00\r\n"
                + "2026-12-03,3,100.00,33.33\r\n");
        assertThat(csv).doesNotContain("Total", "AED,", "5,670");
    }

    @Test
    @DisplayName("The top-dishes file keeps the page's order with rank, name, quantity and plain revenue")
    void topDishesLayout() {
        String csv = text(writer.topDishes(report(List.of(
                new TopDishRow(1, 11L, "Koshari", 68, aed("4420.00")),
                new TopDishRow(2, 12L, "Karkadeh", 50, aed("500.00"))))));

        assertThat(csv).isEqualTo("\uFEFF"
                + "Rank,Dish,Quantity sold,Revenue (AED)\r\n"
                + "1,Koshari,68,4420.00\r\n"
                + "2,Karkadeh,50,500.00\r\n");
    }

    @Test
    @DisplayName("With no dishes sold the top-dishes file holds only its header")
    void emptyTopDishes() {
        assertThat(text(writer.topDishes(report(List.of()))))
                .isEqualTo("\uFEFFRank,Dish,Quantity sold,Revenue (AED)\r\n");
    }

    @Test
    @DisplayName("A name with a comma, a quote or a line break is quoted, with quotes doubled")
    void quoting() {
        assertThat(SalesCsvWriter.text("Molokhia, with Rice")).isEqualTo("\"Molokhia, with Rice\"");
        assertThat(SalesCsvWriter.text("The \"Big\" Koshari")).isEqualTo("\"The \"\"Big\"\" Koshari\"");
        assertThat(SalesCsvWriter.text("Two\nlines")).isEqualTo("\"Two\nlines\"");
        assertThat(SalesCsvWriter.text("Koshari")).isEqualTo("Koshari");
    }

    @Test
    @DisplayName("A name a spreadsheet would run as a formula (= + - @ tab CR) gets a leading ' so it stays text")
    void formulaGuard() {
        assertThat(SalesCsvWriter.text("=HYPERLINK(\"x\")")).isEqualTo("\"'=HYPERLINK(\"\"x\"\")\"");
        assertThat(SalesCsvWriter.text("+971")).isEqualTo("'+971");
        assertThat(SalesCsvWriter.text("-5")).isEqualTo("'-5");
        assertThat(SalesCsvWriter.text("@sum")).isEqualTo("'@sum");
        assertThat(SalesCsvWriter.text("\tTab")).isEqualTo("'\tTab");
        assertThat(SalesCsvWriter.text("\rCR")).isEqualTo("\"'\rCR\"");
        assertThat(SalesCsvWriter.text("Om Ali - warm")).isEqualTo("Om Ali - warm");
    }

    @Test
    @DisplayName("The file names say what they hold and the range")
    void fileNames() {
        assertThat(writer.dailyFileName(RANGE)).isEqualTo("freshbite-daily-sales-2026-12-01-to-2026-12-03.csv");
        assertThat(writer.topDishesFileName(RANGE)).isEqualTo("freshbite-top-dishes-2026-12-01-to-2026-12-03.csv");
    }
}
