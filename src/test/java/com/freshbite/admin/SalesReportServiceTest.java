package com.freshbite.admin;

import static com.freshbite.admin.ReportFixtures.dubai;
import static com.freshbite.admin.ReportFixtures.line;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** Every F8 rule at service level (specs/005-sales-reports tasks.md T013, T014, T026, T030). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Sales reports: range rules, counted orders, Dubai days, top 10 and cash vs card (F8)")
class SalesReportServiceTest {

    /** 20 Dec 2026, 10:00 in Dubai. */
    private static final Instant NOW = Instant.parse("2026-12-20T06:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    @Autowired
    private SalesReportService service;

    @Autowired
    private MutableClock clock;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    private ReportFixtures fx;

    @BeforeEach
    void setUp() {
        clock.set(NOW);
        fx = new ReportFixtures(orders, dishes, accounts, hasher);
        fx.clear();
    }

    private SalesReport report(String from, String to) {
        return service.build(new ReportRange(LocalDate.parse(from), LocalDate.parse(to)));
    }

    private static BigDecimal aed(String amount) {
        return new BigDecimal(amount);
    }

    @Nested
    @DisplayName("Reading the range")
    class ReadingTheRange {

        @Test
        @DisplayName("With no dates the report covers today and the 6 days before it in Dubai, with no message")
        void defaultLastSevenDays() {
            ReportRequest request = service.read(null, null);

            assertThat(request.range()).isEqualTo(new ReportRange(TODAY.minusDays(6), TODAY));
            assertThat(request.fromText()).isEqualTo("2026-12-14");
            assertThat(request.toText()).isEqualTo("2026-12-20");
            assertThat(request.message()).isNull();
            assertThat(request.acceptedForDownload()).isTrue();
        }

        @Test
        @DisplayName("At 21:00 UTC it is already the next day in Dubai, so the default range ends on that Dubai day")
        void defaultUsesDubaiToday() {
            clock.set(Instant.parse("2026-12-19T21:00:00Z")); // 01:00 on 20 Dec in Dubai

            assertThat(service.read(null, null).range()).isEqualTo(new ReportRange(TODAY.minusDays(6), TODAY));
        }

        @Test
        @DisplayName("An empty, impossible, wrongly written or missing date shows 'Enter a valid date.' with the last 7 days")
        void invalidDates() {
            String[][] cases = {
                {"", "2026-12-20"}, {"2026-12-01", ""}, {"2026-13-45", "2026-12-20"}, {"2026-02-30", "2026-03-01"},
                {"20261201", "2026-12-07"}, {"abc", "2026-12-07"}, {"2026-12-01", "2026-12-077"},
                {"2026-12-01xx", "2026-12-07"}, {"２０２６-12-01", "2026-12-07"}, {"2026-12-01", null},
                {null, "2026-12-07"}, {" 2026-12-01", "2026-12-07"}};
            for (String[] c : cases) {
                ReportRequest request = service.read(c[0], c[1]);

                assertThat(request.message()).as("%s / %s", c[0], c[1]).isEqualTo(UserMessages.REPORT_INVALID_DATE);
                assertThat(request.range()).as("%s / %s", c[0], c[1])
                        .isEqualTo(new ReportRange(TODAY.minusDays(6), TODAY));
                assertThat(request.fromText()).isEqualTo("2026-12-14");
                assertThat(request.toText()).isEqualTo("2026-12-20");
                assertThat(request.showsFigures()).isTrue();
                assertThat(request.acceptedForDownload()).isFalse();
            }
        }

        @Test
        @DisplayName("From after To shows its message, no figures, and keeps what staff typed")
        void fromAfterTo() {
            ReportRequest request = service.read("2026-12-07", "2026-12-01");

            assertThat(request.message()).isEqualTo("The start date must be before the end date.");
            assertThat(request.range()).isNull();
            assertThat(request.fromText()).isEqualTo("2026-12-07");
            assertThat(request.toText()).isEqualTo("2026-12-01");
        }

        @Test
        @DisplayName("From after To is the message even when the dates are also more than 366 days apart")
        void fromAfterToWinsOverLength() {
            assertThat(service.read("2028-01-01", "2026-01-01").message())
                    .isEqualTo(UserMessages.REPORT_FROM_AFTER_TO);
        }

        @Test
        @DisplayName("366 days are accepted, including a whole leap year; 367 days show 'Choose a range of up to 366 days.'")
        void rangeLength() {
            assertThat(service.read("2028-01-01", "2028-12-31").range().days()).isEqualTo(366);
            assertThat(service.read("2026-01-01", "2027-01-01").range().days()).isEqualTo(366);

            ReportRequest tooLong = service.read("2025-01-01", "2026-01-02");
            assertThat(tooLong.message()).isEqualTo("Choose a range of up to 366 days.");
            assertThat(tooLong.range()).isNull();
            assertThat(tooLong.fromText()).isEqualTo("2025-01-01");
            assertThat(tooLong.toText()).isEqualTo("2026-01-02");
        }

        @Test
        @DisplayName("The same day as From and To is a one-day range")
        void oneDay() {
            ReportRequest request = service.read("2026-12-05", "2026-12-05");

            assertThat(request.message()).isNull();
            assertThat(request.range().days()).isEqualTo(1);
        }

        @Test
        @DisplayName("A To date next week is accepted with no message")
        void futureAllowed() {
            ReportRequest request = service.read("2026-12-18", "2026-12-27");

            assertThat(request.message()).isNull();
            assertThat(request.range()).isEqualTo(new ReportRange(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 27)));
        }
    }

    @Nested
    @DisplayName("Daily sales")
    class DailySales {

        @Test
        @DisplayName("Of 8 orders only cash orders and paid card orders that are not cancelled are counted")
        void countedOrders() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            Instant at = dubai("2026-12-05T12:00");
            fx.cash(OrderStatus.NEW, at, line(koshari, 1));
            fx.cash(OrderStatus.PREPARING, at, line(koshari, 1));
            fx.cash(OrderStatus.OUT_FOR_DELIVERY, at, line(koshari, 1));
            fx.cash(OrderStatus.DELIVERED, at, line(koshari, 1));
            fx.paidCard(OrderStatus.NEW, at, line(koshari, 1));
            fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, at, line(koshari, 1));
            fx.cash(OrderStatus.CANCELLED, at, line(koshari, 1));
            fx.order(PaymentMethod.CARD, OrderStatus.CANCELLED, true, at, line(koshari, 1));

            SalesReport report = report("2026-12-05", "2026-12-05");

            assertThat(report.total().orders()).isEqualTo(5);
            assertThat(report.total().revenue()).isEqualByComparingTo("325.00");
        }

        @Test
        @DisplayName("An order at 20:30 UTC on 5 Dec counts on 6 Dec, the day it was in Dubai")
        void dubaiDay() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.NEW, Instant.parse("2026-12-05T20:30:00Z"), line(koshari, 1));

            SalesReport report = report("2026-12-05", "2026-12-06");

            assertThat(report.days()).extracting(DailySalesRow::orders).containsExactly(0L, 1L);
        }

        @Test
        @DisplayName("23:59:59 Dubai time counts on that day and 00:00 counts on the next day")
        void midnightBoundaries() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-05T23:59:59"), line(koshari, 1));
            fx.cash(OrderStatus.NEW, dubai("2026-12-06T00:00:00"), line(koshari, 2));

            SalesReport report = report("2026-12-05", "2026-12-06");

            assertThat(report.days()).extracting(DailySalesRow::revenue)
                    .containsExactly(aed("65.00"), aed("130.00"));
            assertThat(report("2026-12-05", "2026-12-05").total().orders()).isEqualTo(1);
        }

        @Test
        @DisplayName("A card order placed at 23:58 and paid at 00:03 Dubai time counts on the day it was placed")
        void cardOrderCountsOnPlacedDay() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            clock.set(dubai("2026-12-06T00:03"));
            fx.paidCard(OrderStatus.NEW, dubai("2026-12-05T23:58"), line(koshari, 1));

            SalesReport report = report("2026-12-05", "2026-12-06");

            assertThat(report.days()).extracting(DailySalesRow::orders).containsExactly(1L, 0L);
        }

        @Test
        @DisplayName("Revenue uses the price copied into the order, not the menu price changed later")
        void copiedPrice() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-05T12:00"), line(koshari, 2));
            MenuItem changed = dishes.findById(koshari.getId()).orElseThrow();
            changed.setPrice(new BigDecimal("70.00"));
            dishes.save(changed);

            assertThat(report("2026-12-05", "2026-12-05").total().revenue()).isEqualByComparingTo("130.00");
        }

        @Test
        @DisplayName("There is one row per day, oldest first, and days with no orders show 0, 0.00 and 0.00")
        void oneRowPerDayWithZeros() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-02T12:00"), line(koshari, 1));

            SalesReport report = report("2026-12-01", "2026-12-03");

            assertThat(report.days()).extracting(DailySalesRow::date).containsExactly(LocalDate.of(2026, 12, 1),
                    LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 3));
            DailySalesRow empty = report.days().get(0);
            assertThat(empty.orders()).isZero();
            assertThat(empty.revenue().toPlainString()).isEqualTo("0.00");
            assertThat(empty.average().toPlainString()).isEqualTo("0.00");
            assertThat(empty.revenueText()).isEqualTo("0.00 AED");
            assertThat(empty.dateText()).isEqualTo("1 Dec 2026");
        }

        @Test
        @DisplayName("The average order value is rounded half up: 100.00 / 3 = 33.33 and 200.00 / 3 = 66.67")
        void averageRoundsHalfUp() {
            MenuItem tea = fx.dish("Tea", "20.00");
            MenuItem cake = fx.dish("Cake", "60.00");
            Instant day1 = dubai("2026-12-01T12:00");
            fx.cash(OrderStatus.NEW, day1, line(tea, 2));
            fx.cash(OrderStatus.NEW, day1, line(tea, 2));
            fx.cash(OrderStatus.NEW, day1, line(tea, 1));
            Instant day2 = dubai("2026-12-02T12:00");
            fx.cash(OrderStatus.NEW, day2, line(cake, 1), line(tea, 1));
            fx.cash(OrderStatus.NEW, day2, line(cake, 1), line(tea, 1));
            fx.cash(OrderStatus.NEW, day2, line(tea, 2));

            SalesReport report = report("2026-12-01", "2026-12-02");

            assertThat(report.days()).extracting(row -> row.average().toPlainString()).containsExactly("33.33", "66.67");
        }

        @Test
        @DisplayName("The Total row holds all orders and revenue of the range and the average over the range")
        void totalRow() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-01T12:00"), line(koshari, 1));
            fx.cash(OrderStatus.NEW, dubai("2026-12-03T12:00"), line(koshari, 2));

            SalesReport report = report("2026-12-01", "2026-12-03");

            assertThat(report.total().date()).isNull();
            assertThat(report.total().orders()).isEqualTo(2);
            assertThat(report.total().revenue().toPlainString()).isEqualTo("195.00");
            assertThat(report.total().average().toPlainString()).isEqualTo("97.50");
            assertThat(report.empty()).isFalse();
        }

        @Test
        @DisplayName("The F8 example: 1-7 Dec holds 42 orders, 5,670.00 AED and an average of 135.00 AED")
        void f8Example() {
            fx.f8Example();

            SalesReport report = report("2026-12-01", "2026-12-07");

            assertThat(report.total().orders()).isEqualTo(42);
            assertThat(report.total().revenueText()).isEqualTo("5,670.00 AED");
            assertThat(report.total().averageText()).isEqualTo("135.00 AED");
            assertThat(report.days()).hasSize(7).allMatch(day -> day.orders() == 6);
        }

        @Test
        @DisplayName("A range with no counted orders is empty, with zeros on every day")
        void emptyRange() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.CANCELLED, dubai("2026-12-02T12:00"), line(koshari, 1));

            SalesReport report = report("2026-12-01", "2026-12-03");

            assertThat(report.empty()).isTrue();
            assertThat(report.days()).hasSize(3).allMatch(day -> day.orders() == 0);
            assertThat(report.total().average().toPlainString()).isEqualTo("0.00");
        }

        @Test
        @DisplayName("A report reads only: orders, statuses and stock are unchanged afterwards")
        void readOnly() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            CustomerOrder order = fx.cash(OrderStatus.PREPARING, dubai("2026-12-02T12:00"), line(koshari, 3));
            long count = orders.count();

            report("2026-12-01", "2026-12-03");
            service.read("2026-12-01", "2026-12-03");

            assertThat(orders.count()).isEqualTo(count);
            CustomerOrder reread = orders.findById(order.getId()).orElseThrow();
            assertThat(reread.getStatus()).isEqualTo(OrderStatus.PREPARING);
            assertThat(reread.getTotal()).isEqualByComparingTo("195.00");
            assertThat(dishes.findById(koshari.getId()).orElseThrow().getStock()).isEqualTo(50);
        }
    }

    @Nested
    @DisplayName("Top 10 dishes")
    class TopDishes {

        @Test
        @DisplayName("With 12 dishes sold, the 10 with the highest quantity are listed, highest first, ranked 1 to 10")
        void topTenOfTwelve() {
            for (int i = 1; i <= 12; i++) {
                MenuItem dish = fx.dish("Dish " + (char) ('A' + i - 1), "10.00");
                fx.cash(OrderStatus.NEW, dubai("2026-12-02T12:00"), line(dish, i));
            }

            List<TopDishRow> top = report("2026-12-01", "2026-12-03").topDishes();

            assertThat(top).hasSize(10);
            assertThat(top).extracting(TopDishRow::quantity).containsExactly(12L, 11L, 10L, 9L, 8L, 7L, 6L, 5L, 4L, 3L);
            assertThat(top).extracting(TopDishRow::rank).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
            assertThat(top.get(0).name()).isEqualTo("Dish L");
            assertThat(top.get(0).revenue().toPlainString()).isEqualTo("120.00");
        }

        @Test
        @DisplayName("The F8 example puts Koshari first with 68 portions")
        void f8ExampleKoshariFirst() {
            fx.f8Example();

            TopDishRow first = report("2026-12-01", "2026-12-07").topDishes().get(0);

            assertThat(first.name()).isEqualTo("Koshari");
            assertThat(first.quantity()).isEqualTo(68);
            assertThat(first.revenueText()).isEqualTo("4,420.00 AED");
        }

        @Test
        @DisplayName("A dish sold at 65.00 and later at 70.00 earns the sum of its copied prices")
        void revenueFromCopiedPrices() {
            MenuItem koshari = fx.dish("Koshari", "70.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-01T12:00"), line(koshari, "Koshari", "65.00", 2));
            fx.cash(OrderStatus.NEW, dubai("2026-12-02T12:00"), line(koshari, 1));

            TopDishRow row = report("2026-12-01", "2026-12-02").topDishes().get(0);

            assertThat(row.quantity()).isEqualTo(3);
            assertThat(row.revenue().toPlainString()).isEqualTo("200.00");
        }

        @Test
        @DisplayName("Portions in cancelled orders or orders still awaiting card payment are not counted")
        void onlyCountedPortions() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-01T12:00"), line(koshari, 1));
            fx.cash(OrderStatus.CANCELLED, dubai("2026-12-01T12:00"), line(koshari, 9));
            fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, dubai("2026-12-01T12:00"),
                    line(koshari, 9));

            assertThat(report("2026-12-01", "2026-12-01").topDishes().get(0).quantity()).isEqualTo(1);
        }

        @Test
        @DisplayName("Equal quantities are ordered by higher revenue first, then by name A to Z")
        void tieBreaks() {
            MenuItem cheap = fx.dish("Aish", "5.00");
            MenuItem dear = fx.dish("Zalabya", "20.00");
            MenuItem b = fx.dish("Basbousa", "10.00");
            MenuItem a = fx.dish("Atayef", "10.00");
            Instant at = dubai("2026-12-01T12:00");
            fx.cash(OrderStatus.NEW, at, line(cheap, 2), line(dear, 2), line(b, 2), line(a, 2));

            assertThat(report("2026-12-01", "2026-12-01").topDishes()).extracting(TopDishRow::name)
                    .containsExactly("Zalabya", "Atayef", "Basbousa", "Aish");
        }

        @Test
        @DisplayName("When the 10th and 11th dishes tie, the table still has exactly 10 rows and the 11th is left out")
        void tieAtTenthPlace() {
            Instant at = dubai("2026-12-01T12:00");
            for (int i = 1; i <= 9; i++) {
                fx.cash(OrderStatus.NEW, at, line(fx.dish("Top " + i, "10.00"), 10 + i));
            }
            fx.cash(OrderStatus.NEW, at, line(fx.dish("Kept", "10.00"), 5));
            fx.cash(OrderStatus.NEW, at, line(fx.dish("Left out", "10.00"), 5));

            List<TopDishRow> top = report("2026-12-01", "2026-12-01").topDishes();

            assertThat(top).hasSize(10);
            assertThat(top.get(9).name()).isEqualTo("Kept");
            assertThat(top).extracting(TopDishRow::name).doesNotContain("Left out");
        }

        @Test
        @DisplayName("A dish renamed during the range is one row, under the name of its most recent order")
        void renamedDishIsOneRow() {
            MenuItem dish = fx.dish("Molokhia with Rice", "55.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-01T12:00"), line(dish, "Molokhia", "50.00", 1));
            fx.cash(OrderStatus.NEW, dubai("2026-12-02T12:00"), line(dish, 2));

            List<TopDishRow> top = report("2026-12-01", "2026-12-02").topDishes();

            assertThat(top).hasSize(1);
            assertThat(top.get(0).name()).isEqualTo("Molokhia with Rice");
            assertThat(top.get(0).quantity()).isEqualTo(3);
            assertThat(top.get(0).revenue().toPlainString()).isEqualTo("160.00");
        }

        @Test
        @DisplayName("A dish that is hidden from the menu now is still listed if it sold in the range")
        void hiddenDishStillListed() {
            MenuItem fatta = fx.dish("Fatta", "70.00", false);
            fx.cash(OrderStatus.NEW, dubai("2026-12-01T12:00"), line(fatta, 1));

            assertThat(report("2026-12-01", "2026-12-01").topDishes()).extracting(TopDishRow::name)
                    .containsExactly("Fatta");
        }

        @Test
        @DisplayName("With fewer than 10 dishes sold only those are listed; with no sales the list is empty")
        void fewerThanTen() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-01T12:00"), line(koshari, 1));

            assertThat(report("2026-12-01", "2026-12-01").topDishes()).hasSize(1);
            assertThat(report("2026-12-02", "2026-12-02").topDishes()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Cash and card")
    class CashAndCard {

        @Test
        @DisplayName("The F8 example: cash 25 orders and card 17 orders, adding up to the totals")
        void f8Example() {
            fx.f8Example();

            SalesReport report = report("2026-12-01", "2026-12-07");

            assertThat(report.byMethod()).extracting(PaymentMethodRow::label).containsExactly("Cash", "Card");
            assertThat(report.byMethod()).extracting(PaymentMethodRow::orders).containsExactly(25L, 17L);
            assertThat(report.byMethod().get(0).revenue().add(report.byMethod().get(1).revenue()))
                    .isEqualByComparingTo(report.total().revenue());
        }

        @Test
        @DisplayName("Cash plus card always equals the range totals, for orders and for revenue")
        void sumsMatchTotals() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.DELIVERED, dubai("2026-12-01T12:00"), line(koshari, 1));
            fx.paidCard(OrderStatus.PREPARING, dubai("2026-12-02T12:00"), line(koshari, 3));

            SalesReport report = report("2026-12-01", "2026-12-02");

            assertThat(report.byMethod().get(0).orders() + report.byMethod().get(1).orders())
                    .isEqualTo(report.total().orders());
            assertThat(report.byMethod().get(0).revenue().toPlainString()).isEqualTo("65.00");
            assertThat(report.byMethod().get(1).revenue().toPlainString()).isEqualTo("195.00");
        }

        @Test
        @DisplayName("With only cash orders the Card row is still shown, with 0 and 0.00 AED")
        void cardRowAlwaysShown() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.cash(OrderStatus.NEW, dubai("2026-12-01T12:00"), line(koshari, 1));

            PaymentMethodRow card = report("2026-12-01", "2026-12-01").byMethod().get(1);

            assertThat(card.method()).isEqualTo(PaymentMethod.CARD);
            assertThat(card.orders()).isZero();
            assertThat(card.revenueText()).isEqualTo("0.00 AED");
        }

        @Test
        @DisplayName("An empty range has both rows at zero, and a cancelled paid card order is not in the Card row")
        void emptyAndCancelledPaid() {
            MenuItem koshari = fx.dish("Koshari", "65.00");
            fx.order(PaymentMethod.CARD, OrderStatus.CANCELLED, true, dubai("2026-12-01T12:00"), line(koshari, 1));

            SalesReport report = report("2026-12-01", "2026-12-01");

            assertThat(report.byMethod()).hasSize(2).allMatch(row -> row.orders() == 0
                    && row.revenue().toPlainString().equals("0.00"));
        }
    }
}
