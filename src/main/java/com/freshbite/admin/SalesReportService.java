package com.freshbite.admin;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.common.DubaiTime;
import com.freshbite.common.UserMessages;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.CustomerOrderRepository.ReportLine;
import com.freshbite.order.PaymentMethod;

/**
 * Every F8 rule (docs/REQUIREMENTS.md F8; specs/005-sales-reports research.md R1 to R4):
 * reading and checking the From/To range, which orders count, Dubai days, the daily rows and the
 * Total row, the top 10 dishes and cash vs card. It only reads: a report never changes data.
 */
@Service
public class SalesReportService {

    static final int MAX_DAYS = 366;
    static final int TOP_DISHES = 10;

    /** Exactly yyyy-MM-dd with ASCII digits; anything else is not a date (research.md R3). */
    private static final Pattern DATE_TEXT = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("uuuu-MM-dd", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final CustomerOrderRepository orders;
    private final Clock clock;

    public SalesReportService(CustomerOrderRepository orders, Clock clock) {
        this.orders = orders;
        this.clock = clock;
    }

    // ---------------------------------------------------------------- the range (FR-004 to FR-008a)

    /**
     * Reads the From and To text as sent ({@code null} when a parameter is absent). The checks run
     * in this order (research.md R3): both absent, a date that can't be read, From after To, more
     * than 366 days. Dates in the future are allowed (FR-007a).
     */
    public ReportRequest read(String fromText, String toText) {
        ReportRange defaultRange = ReportRange.lastSevenDays(LocalDate.now(clock.withZone(DubaiTime.ZONE)));
        if (fromText == null && toText == null) {
            return withDefault(defaultRange, null);
        }
        LocalDate from = parse(fromText);
        LocalDate to = parse(toText);
        if (from == null || to == null) {
            return withDefault(defaultRange, UserMessages.REPORT_INVALID_DATE);
        }
        if (from.isAfter(to)) {
            return new ReportRequest(null, fromText, toText, UserMessages.REPORT_FROM_AFTER_TO);
        }
        ReportRange range = new ReportRange(from, to);
        if (range.days() > MAX_DAYS) {
            return new ReportRequest(null, fromText, toText, UserMessages.REPORT_RANGE_TOO_LONG);
        }
        return new ReportRequest(range, fromText, toText, null);
    }

    private static ReportRequest withDefault(ReportRange range, String message) {
        return new ReportRequest(range, range.from().toString(), range.to().toString(), message);
    }

    /** A real calendar date written as yyyy-MM-dd, or {@code null}. */
    private static LocalDate parse(String text) {
        if (text == null || !DATE_TEXT.matcher(text).matches()) {
            return null;
        }
        try {
            return LocalDate.parse(text, DATE);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- the report (FR-010 to FR-023)

    /**
     * The report for an accepted range, from one read-only query of the counted orders' lines
     * (research.md R2). All money is summed exactly from the copied prices (R-5) and rounded half
     * up to 2 decimals only for averages (R4).
     */
    @Transactional(readOnly = true)
    public SalesReport build(ReportRange range) {
        List<ReportLine> lines = orders.reportLines(range.startInstant(), range.endInstant());

        Map<LocalDate, Tally> perDay = new HashMap<>();
        Map<PaymentMethod, Tally> perMethod = new EnumMap<>(PaymentMethod.class);
        Map<Long, DishTally> perDish = new LinkedHashMap<>();
        Tally all = new Tally();

        for (ReportLine line : lines) {
            BigDecimal revenue = line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity()));
            LocalDate day = line.getCreatedAt().atZone(DubaiTime.ZONE).toLocalDate();
            perDay.computeIfAbsent(day, d -> new Tally()).add(line.getOrderId(), revenue);
            perMethod.computeIfAbsent(line.getPaymentMethod(), m -> new Tally()).add(line.getOrderId(), revenue);
            all.add(line.getOrderId(), revenue);
            // Lines come oldest order first, so the last name seen is the most recent one (FR-019).
            perDish.computeIfAbsent(line.getMenuItemId(), id -> new DishTally())
                    .add(line.getItemName(), line.getQuantity(), revenue);
        }

        List<DailySalesRow> days = new ArrayList<>();
        for (LocalDate date : range.dates()) {
            days.add(perDay.getOrDefault(date, new Tally()).row(date));
        }
        List<PaymentMethodRow> byMethod = List.of(
                perMethod.getOrDefault(PaymentMethod.CASH, new Tally()).methodRow(PaymentMethod.CASH),
                perMethod.getOrDefault(PaymentMethod.CARD, new Tally()).methodRow(PaymentMethod.CARD));
        return new SalesReport(range, days, all.row(null), topDishes(perDish), byMethod);
    }

    /** Quantity high to low, then revenue high to low, then name A to Z; never more than 10 (FR-017, FR-018). */
    private static List<TopDishRow> topDishes(Map<Long, DishTally> perDish) {
        Comparator<Map.Entry<Long, DishTally>> order = Comparator
                .comparing((Map.Entry<Long, DishTally> e) -> e.getValue().quantity, Comparator.reverseOrder())
                .thenComparing(e -> e.getValue().revenue, Comparator.reverseOrder())
                .thenComparing(e -> e.getValue().name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(e -> e.getValue().name);
        List<Map.Entry<Long, DishTally>> sorted = perDish.entrySet().stream().sorted(order).limit(TOP_DISHES).toList();
        List<TopDishRow> rows = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            DishTally dish = sorted.get(i).getValue();
            rows.add(new TopDishRow(i + 1, sorted.get(i).getKey(), dish.name, dish.quantity, money(dish.revenue)));
        }
        return rows;
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    /** Distinct orders and their line revenue. */
    private static final class Tally {
        private final Set<Long> orderIds = new HashSet<>();
        private BigDecimal revenue = ZERO;

        void add(long orderId, BigDecimal lineRevenue) {
            orderIds.add(orderId);
            revenue = revenue.add(lineRevenue);
        }

        BigDecimal average() {
            return orderIds.isEmpty() ? ZERO
                    : revenue.divide(BigDecimal.valueOf(orderIds.size()), 2, RoundingMode.HALF_UP);
        }

        DailySalesRow row(LocalDate date) {
            return new DailySalesRow(date, orderIds.size(), money(revenue), average());
        }

        PaymentMethodRow methodRow(PaymentMethod method) {
            return new PaymentMethodRow(method, orderIds.size(), money(revenue));
        }
    }

    /** One dish: portions, revenue and the latest copied name. */
    private static final class DishTally {
        private long quantity;
        private BigDecimal revenue = ZERO;
        private String name;

        void add(String copiedName, int portions, BigDecimal lineRevenue) {
            name = copiedName;
            quantity += portions;
            revenue = revenue.add(lineRevenue);
        }
    }
}
