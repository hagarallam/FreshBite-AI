package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CheckoutForm;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.PlaceOrderResult;

/**
 * Shared set-up for the card payment tests: one Spring context with {@link FakePaymentGateway},
 * Koshari (65.00 AED, 30 left) and Basbousa (30.00 AED, 20 left).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(FakeGatewayConfig.class)
abstract class CardOrderTestBase {

    @Autowired
    CustomerAccountRepository accounts;

    /** The buyer's name and mobile: every order takes them from the account (C-5). */
    static final String NAME = AccountFixtures.NAME;
    static final String MOBILE_STORED = AccountFixtures.MOBILE;
    static final String ADDRESS = "Villa 12, Al Wasl Road, Dubai";
    static final CheckoutForm CARD_FORM = new CheckoutForm(ADDRESS, "CARD");
    static final CheckoutForm CASH_FORM = new CheckoutForm(ADDRESS, "CASH");
    static final String BASE_URL = "http://localhost";

    @Autowired
    OrderService orderService;

    @Autowired
    PaymentService paymentService;

    @Autowired
    CartService cartService;

    @Autowired
    MenuItemRepository dishes;

    @Autowired
    CustomerOrderRepository orders;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    FakePaymentGateway gateway;

    MenuItem koshari;
    MenuItem basbousa;

    @BeforeEach
    void setUpCardOrders() {
        gateway.reset();
        orders.deleteAll();
        dishes.deleteAll();
        koshari = save("Koshari", "65.00", 30);
        basbousa = save("Basbousa", "30.00", 20);
    }

    /** 2 Koshari + 1 Basbousa (160.00 AED) by card; returns the order as stored. */
    CustomerOrder placeCardOrder() {
        return place(CARD_FORM, new Cart());
    }

    CustomerOrder place(CheckoutForm form, Cart cart) {
        assertThat(cartService.addOne(cart, koshari.getId()).ok()).isTrue();
        assertThat(cartService.addOne(cart, koshari.getId()).ok()).isTrue();
        assertThat(cartService.addOne(cart, basbousa.getId()).ok()).isTrue();
        PlaceOrderResult result = orderService.placeOrder(cart, form, BASE_URL, AccountFixtures.buyer(accounts));
        assertThat(result).isInstanceOf(PlaceOrderResult.Placed.class);
        return order(((PlaceOrderResult.Placed) result).orderId());
    }

    CustomerOrder order(String publicId) {
        return orders.findByPublicId(publicId).orElseThrow();
    }

    CustomerOrder order(Long id) {
        return orders.findById(id).orElseThrow();
    }

    int stockOf(MenuItem dish) {
        return dishes.findById(dish.getId()).orElseThrow().getStock();
    }

    void setStock(MenuItem dish, int stock) {
        MenuItem fresh = dishes.findById(dish.getId()).orElseThrow();
        fresh.setStock(stock);
        dishes.save(fresh);
    }

    void hide(MenuItem dish) {
        MenuItem fresh = dishes.findById(dish.getId()).orElseThrow();
        fresh.setActive(false);
        dishes.save(fresh);
    }

    MenuItem save(String name, String price, int stock) {
        return dishes.save(new MenuItem(name, "Fake description of " + name, Category.MAINS, new BigDecimal(price),
                stock, true));
    }
}
