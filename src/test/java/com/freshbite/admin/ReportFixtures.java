package com.freshbite.admin;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.common.DubaiTime;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * Made-up dishes, one customer account and orders at exact times for the F8 report tests
 * (specs/005-sales-reports tasks.md T011). Every order reaches its status the allowed way, and is
 * linked to an account with {@link #EMAIL}, so the "no personal data" checks can find an email if
 * one ever leaked into a report.
 */
final class ReportFixtures {

    static final String NAME = "Layla Fake-Customer";
    static final String MOBILE = "+971559876543";
    static final String ADDRESS = "Fake Villa 77, Fake Street, Dubai";
    static final String EMAIL = "layla.fake@example.com";

    private final CustomerOrderRepository orders;
    private final MenuItemRepository dishes;
    private final CustomerAccountRepository accounts;
    private final CustomerPasswordHasher hasher;
    private CustomerAccount account;

    ReportFixtures(CustomerOrderRepository orders, MenuItemRepository dishes, CustomerAccountRepository accounts,
            CustomerPasswordHasher hasher) {
        this.orders = orders;
        this.dishes = dishes;
        this.accounts = accounts;
        this.hasher = hasher;
    }

    void clear() {
        orders.deleteAll();
        dishes.deleteAll();
        accounts.deleteAll();
        account = null;
    }

    /** A moment given as Dubai wall-clock time, e.g. {@code dubai("2026-12-05T23:59:59")}. */
    static Instant dubai(String localDateTime) {
        return LocalDateTime.parse(localDateTime).atZone(DubaiTime.ZONE).toInstant();
    }

    static Instant dubai(LocalDate day, int hour, int minute) {
        return day.atTime(hour, minute).atZone(DubaiTime.ZONE).toInstant();
    }

    MenuItem dish(String name, String price) {
        return dish(name, price, true);
    }

    MenuItem dish(String name, String price, boolean visible) {
        return dishes.save(new MenuItem(name, "Fake description of " + name, Category.MAINS, new BigDecimal(price),
                50, visible));
    }

    /** A line with the dish's current name and price copied, as checkout does. */
    static Line line(MenuItem dish, int quantity) {
        return new Line(dish.getId(), dish.getName(), dish.getPrice(), quantity);
    }

    /** A line with a given copied name and price (an older price or name, R-5). */
    static Line line(MenuItem dish, String copiedName, String copiedPrice, int quantity) {
        return new Line(dish.getId(), copiedName, new BigDecimal(copiedPrice), quantity);
    }

    CustomerOrder cash(OrderStatus status, Instant placed, Line... lines) {
        return order(PaymentMethod.CASH, status, false, placed, lines);
    }

    CustomerOrder paidCard(OrderStatus status, Instant placed, Line... lines) {
        return order(PaymentMethod.CARD, status, true, placed, lines);
    }

    /**
     * An order in the given status. Cash starts NEW; card starts AWAITING_PAYMENT, is marked paid
     * when {@code paid}, and only a paid card order moves on to NEW. A cancelled order is cancelled
     * from its starting status (a paid cancelled card order was paid after it was cancelled).
     */
    CustomerOrder order(PaymentMethod method, OrderStatus status, boolean paid, Instant placed, Line... lines) {
        OrderStatus start = method == PaymentMethod.CASH ? OrderStatus.NEW : OrderStatus.AWAITING_PAYMENT;
        CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), NAME, MOBILE, ADDRESS, method, start,
                placed);
        for (Line line : lines) {
            order.addLine(line.dishId(), line.name(), line.price(), line.quantity());
        }
        order.linkToCustomer(account().getId());
        if (status == OrderStatus.CANCELLED) {
            order.moveTo(OrderStatus.CANCELLED);
        } else if (status != start) {
            if (start == OrderStatus.AWAITING_PAYMENT) {
                if (!paid) {
                    throw new IllegalArgumentException("An unpaid card order never leaves AWAITING_PAYMENT");
                }
                order.moveTo(OrderStatus.NEW);
            }
            for (OrderStatus next : List.of(OrderStatus.PREPARING, OrderStatus.OUT_FOR_DELIVERY,
                    OrderStatus.DELIVERED)) {
                if (order.getStatus() == status) {
                    break;
                }
                order.moveTo(next);
            }
        }
        if (paid) {
            order.markPaid();
        }
        order = orders.saveAndFlush(order);
        order.assignOrderNumber();
        return orders.saveAndFlush(order);
    }

    private CustomerAccount account() {
        if (account == null) {
            account = new AccountFixtures(accounts, hasher).account(EMAIL, ADDRESS);
        }
        return account;
    }

    /**
     * The F8 example (docs/REQUIREMENTS.md F8): 1-7 Dec 2026, 42 counted orders (6 a day), revenue
     * 5,670.00 AED, average 135.00 AED, Koshari first with 68 portions, cash 25 / card 17. Also
     * places orders that must not count (cancelled, awaiting payment) and one outside the range.
     */
    Example f8Example() {
        MenuItem koshari = dish("Koshari", "65.00");
        MenuItem basbousa = dish("Basbousa", "30.00");
        MenuItem karkadeh = dish("Karkadeh", "10.00");
        List<OrderStatus> statuses = List.of(OrderStatus.NEW, OrderStatus.PREPARING, OrderStatus.OUT_FOR_DELIVERY,
                OrderStatus.DELIVERED);
        // Koshari: 26 orders x 2 + 16 x 1 = 68; Basbousa: 25 x 1; Karkadeh: 8 x 2 + 34 x 1 = 50.
        // Revenue: 68 x 65 + 25 x 30 + 50 x 10 = 4,420 + 750 + 500 = 5,670.00.
        List<CustomerOrder> placed = new ArrayList<>();
        for (int i = 0; i < 42; i++) {
            LocalDate day = LocalDate.of(2026, 12, 1).plusDays(i / 6);
            Instant at = dubai(day, 10 + i % 6, 15);
            List<Line> lines = new ArrayList<>();
            lines.add(line(koshari, i < 26 ? 2 : 1));
            if (i < 25) {
                lines.add(line(basbousa, 1));
            }
            lines.add(line(karkadeh, i < 8 ? 2 : 1));
            OrderStatus status = statuses.get(i % statuses.size());
            Line[] array = lines.toArray(Line[]::new);
            placed.add(i < 25 ? cash(status, at, array) : paidCard(status, at, array));
        }
        // Not counted: cancelled cash, cancelled paid card, card awaiting payment; and one day outside.
        cash(OrderStatus.CANCELLED, dubai("2026-12-03T12:00"), line(koshari, 5));
        order(PaymentMethod.CARD, OrderStatus.CANCELLED, true, dubai("2026-12-04T12:00"), line(koshari, 5));
        order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, dubai("2026-12-05T12:00"), line(koshari, 5));
        cash(OrderStatus.NEW, dubai("2026-12-08T00:00"), line(koshari, 5));
        return new Example(koshari, basbousa, karkadeh, placed);
    }

    record Line(long dishId, String name, BigDecimal price, int quantity) {
    }

    record Example(MenuItem koshari, MenuItem basbousa, MenuItem karkadeh, List<CustomerOrder> counted) {
    }
}
