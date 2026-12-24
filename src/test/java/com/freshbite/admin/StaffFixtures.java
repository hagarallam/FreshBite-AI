package com.freshbite.admin;

import java.math.BigDecimal;
import java.time.Instant;

import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/** Made-up dishes and orders for the staff tests, saved through the repositories. */
final class StaffFixtures {

    static final Instant T0 = Instant.parse("2026-12-18T09:30:00Z");
    static final String NAME = "Mona Ahmed";
    static final String MOBILE = "+971501234567";
    static final String ADDRESS = "Villa 12, Al Wasl Road, Dubai";

    private final CustomerOrderRepository orders;
    private final MenuItemRepository dishes;

    StaffFixtures(CustomerOrderRepository orders, MenuItemRepository dishes) {
        this.orders = orders;
        this.dishes = dishes;
    }

    void clear() {
        orders.deleteAll();
        dishes.deleteAll();
    }

    MenuItem dish(String name, String price, int stock) {
        return dish(name, price, stock, true, Category.MAINS);
    }

    MenuItem dish(String name, String price, int stock, boolean visible, Category category) {
        return dishes.save(new MenuItem(name, "Fake description of " + name, category, new BigDecimal(price), stock,
                visible));
    }

    /** A cash order in the given status with the given lines (dish, quantity, dish, quantity…). */
    CustomerOrder cash(OrderStatus status, Instant placed, Object... lines) {
        return order(PaymentMethod.CASH, status, false, placed, NAME, lines);
    }

    CustomerOrder order(PaymentMethod method, OrderStatus status, boolean paid, Instant placed, String name,
            Object... lines) {
        CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), name, MOBILE, ADDRESS, method, status,
                placed);
        for (int i = 0; i < lines.length; i += 2) {
            MenuItem dish = (MenuItem) lines[i];
            order.addLine(dish.getId(), dish.getName(), dish.getPrice(), (Integer) lines[i + 1]);
        }
        if (paid) {
            order.markPaid();
        }
        order = orders.saveAndFlush(order);
        order.assignOrderNumber();
        return orders.saveAndFlush(order);
    }

    int stock(MenuItem dish) {
        return dishes.findById(dish.getId()).orElseThrow().getStock();
    }

    MenuItem reload(MenuItem dish) {
        return dishes.findById(dish.getId()).orElseThrow();
    }

    OrderStatus status(CustomerOrder order) {
        return orders.findById(order.getId()).orElseThrow().getStatus();
    }

    CustomerOrder reload(CustomerOrder order) {
        return orders.findById(order.getId()).orElseThrow();
    }
}
