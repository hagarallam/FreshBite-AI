package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Two customers can never both buy the last portion (F3, REL-1)")
class OrderConcurrencyTest {

    @Autowired
    private CustomerAccountRepository accounts;

    private static final CheckoutForm FORM = new CheckoutForm("Villa 12, Dubai", "CASH");

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
    }

    @RepeatedTest(5)
    @DisplayName("20 customers order the last Om Ali at the same moment: exactly 1 order, 19 told \"Om Ali is no longer available.\", stock 0")
    void lastPortion() throws Exception {
        MenuItem omAli = save("Om Ali", 1);
        List<Cart> carts = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            Cart cart = new Cart();
            assertThat(cartService.addOne(cart, omAli.getId()).ok()).isTrue();
            carts.add(cart);
        }

        List<PlaceOrderResult> results = placeAllAtOnce(carts);

        long placed = results.stream().filter(PlaceOrderResult.Placed.class::isInstance).count();
        List<String> messages = results.stream().filter(PlaceOrderResult.Refused.class::isInstance)
                .map(r -> ((PlaceOrderResult.Refused) r).errors().line(omAli.getId()))
                .toList();
        assertThat(placed).isEqualTo(1);
        assertThat(messages).hasSize(19).containsOnly("Om Ali is no longer available.");
        assertThat(orders.count()).isEqualTo(1);
        assertThat(dishes.findById(omAli.getId()).orElseThrow().getStock()).isZero();
    }

    @Test
    @DisplayName("Two orders with the same two dishes in opposite cart order both finish, with no deadlock")
    void noDeadlock() throws Exception {
        MenuItem koshari = save("Koshari", 100);
        MenuItem basbousa = save("Basbousa", 100);
        for (int round = 0; round < 10; round++) {
            Cart first = new Cart();
            cartService.addOne(first, koshari.getId());
            cartService.addOne(first, basbousa.getId());
            Cart second = new Cart();
            cartService.addOne(second, basbousa.getId());
            cartService.addOne(second, koshari.getId());

            List<PlaceOrderResult> results = placeAllAtOnce(List.of(first, second));

            assertThat(results).allMatch(PlaceOrderResult.Placed.class::isInstance);
        }
        assertThat(orders.count()).isEqualTo(20);
        assertThat(dishes.findById(koshari.getId()).orElseThrow().getStock()).isEqualTo(80);
        assertThat(dishes.findById(basbousa.getId()).orElseThrow().getStock()).isEqualTo(80);
    }

    private List<PlaceOrderResult> placeAllAtOnce(List<Cart> carts) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(carts.size());
        try {
            List<Future<PlaceOrderResult>> futures = new ArrayList<>();
            Long buyer = AccountFixtures.buyer(accounts);
            for (Cart cart : carts) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return orderService.placeOrder(cart, FORM, null, buyer);
                }));
            }
            start.countDown();
            List<PlaceOrderResult> results = new ArrayList<>();
            for (Future<PlaceOrderResult> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private MenuItem save(String name, int stock) {
        return dishes.save(new MenuItem(name, "Fake description of " + name, Category.DESSERTS,
                new BigDecimal("35.00"), stock, true));
    }
}
