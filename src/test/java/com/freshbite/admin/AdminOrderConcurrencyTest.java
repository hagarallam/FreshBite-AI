package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CheckoutForm;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PlaceOrderResult;

/** Two tabs, a double click, or staff and a customer at the same moment (F5 FR-019; research.md R7). */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Staff changes at the same moment act once, and never deadlock with a customer's order (F5)")
class AdminOrderConcurrencyTest {

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private AdminOrderService service;

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    private StaffFixtures fx;

    @BeforeEach
    void setUp() {
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
    }

    private static <T> List<T> together(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    @RepeatedTest(5)
    @DisplayName("Two tabs cancel the same NEW order at once: one cancels, the other is refused, stock comes back once")
    void doubleCancel() throws Exception {
        MenuItem koshari = fx.dish("Koshari", "65.00", 5);
        String n = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2).getOrderNumber();

        List<StatusChangeResult> results = together(List.of(() -> service.cancel(n), () -> service.cancel(n)));

        assertThat(results).filteredOn(StatusChangeResult.Changed.class::isInstance).hasSize(1);
        assertThat(results).filteredOn(StatusChangeResult.Refused.class::isInstance).hasSize(1);
        assertThat(fx.stock(koshari)).isEqualTo(7);
    }

    @RepeatedTest(5)
    @DisplayName("Two tabs press Preparing at once: the order moves exactly one step")
    void doubleAdvance() throws Exception {
        MenuItem koshari = fx.dish("Koshari", "65.00", 5);
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        String n = order.getOrderNumber();

        List<StatusChangeResult> results = together(List.of(() -> service.advance(n, "PREPARING"),
                () -> service.advance(n, "PREPARING")));

        assertThat(results).filteredOn(StatusChangeResult.Changed.class::isInstance).hasSize(1);
        assertThat(fx.status(order)).isEqualTo(OrderStatus.PREPARING);
    }

    @RepeatedTest(5)
    @DisplayName("A staff cancel and a customer order of the same dish at once both finish, and the stock adds up")
    void cancelAndOrderTogether() throws Exception {
        MenuItem koshari = fx.dish("Koshari", "65.00", 10);
        MenuItem basbousa = fx.dish("Basbousa", "30.00", 10);
        String n = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2, basbousa, 1).getOrderNumber();
        Cart cart = new Cart();
        assertThat(cartService.addOne(cart, basbousa.getId()).ok()).isTrue();
        assertThat(cartService.addOne(cart, koshari.getId()).ok()).isTrue();
        assertThat(cartService.addOne(cart, koshari.getId()).ok()).isTrue();
        CheckoutForm form = new CheckoutForm("Flat 4, Jumeirah, Dubai", "CASH");

        Long buyer = AccountFixtures.buyer(accounts);
        List<Object> results = together(List.of(() -> service.cancel(n),
                () -> orderService.placeOrder(cart, form, null, buyer)));

        assertThat(results.get(0)).isInstanceOf(StatusChangeResult.Changed.class);
        assertThat(results.get(1)).isInstanceOf(PlaceOrderResult.Placed.class);
        assertThat(fx.stock(koshari)).isEqualTo(10 - 2 + 2);
        assertThat(fx.stock(basbousa)).isEqualTo(10 - 1 + 1);
    }
}
