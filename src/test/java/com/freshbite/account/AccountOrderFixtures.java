package com.freshbite.account;

import java.math.BigDecimal;
import java.time.Instant;

import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * Made-up orders for the "My orders" tests (F7), saved with a number through the repository.
 * Lines are given as name, price, quantity, name, price, quantity…
 */
public final class AccountOrderFixtures {

    /** 13:30 Dubai time on 18 Dec 2026. */
    public static final Instant PLACED = Instant.parse("2026-12-18T09:30:00Z");

    private final CustomerOrderRepository orders;

    public AccountOrderFixtures(CustomerOrderRepository orders) {
        this.orders = orders;
    }

    /** A cash order of this account: 2 × Koshari 65.00 + 1 × Basbousa 30.00 = 160.00 AED, 3 items. */
    public CustomerOrder owned(CustomerAccount account, Instant placed) {
        return order(account.getId(), PaymentMethod.CASH, OrderStatus.NEW, false, placed,
                "Koshari", "65.00", 2, "Basbousa", "30.00", 1);
    }

    /** A guest order (no account) with the same name and mobile as the account. */
    public CustomerOrder guest(CustomerAccount account, Instant placed) {
        return order(null, PaymentMethod.CASH, OrderStatus.NEW, false, placed, account.getName(), account.getMobile(),
                AccountFixtures.ADDRESS, "Koshari", "65.00", 1);
    }

    public CustomerOrder order(Long customerId, PaymentMethod method, OrderStatus status, boolean paid,
            Instant placed, Object... lines) {
        return order(customerId, method, status, paid, placed, AccountFixtures.NAME, AccountFixtures.MOBILE,
                AccountFixtures.ADDRESS, lines);
    }

    public CustomerOrder order(Long customerId, PaymentMethod method, OrderStatus status, boolean paid,
            Instant placed, String name, String mobile, String address, Object... lines) {
        CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), name, mobile, address, method, status,
                placed);
        for (int i = 0; i < lines.length; i += 3) {
            order.addLine(i + 1L, (String) lines[i], new BigDecimal((String) lines[i + 1]), (Integer) lines[i + 2]);
        }
        if (paid) {
            order.markPaid();
        }
        if (customerId != null) {
            order.linkToCustomer(customerId);
        }
        order = orders.saveAndFlush(order);
        order.assignOrderNumber();
        return orders.saveAndFlush(order);
    }
}
