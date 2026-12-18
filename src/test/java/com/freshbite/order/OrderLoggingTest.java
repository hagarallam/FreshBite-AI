package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

@SpringBootTest
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Logs name the order, never the customer (FR-036, PRI-3)")
class OrderLoggingTest {

    private static final String NAME = "Mona Fakename";
    private static final String MOBILE = "0509876543";
    private static final String ADDRESS = "Villa 77, Fake Street, Al Barsha, Dubai";

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    private MenuItem koshari;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        koshari = dishes.save(new MenuItem("Koshari", "Fake description", Category.MAINS, new BigDecimal("65.00"), 30,
                true));
    }

    @Test
    @DisplayName("Placing a cash order logs the order number, but not the name, mobile or address")
    void cashOrderLog(CapturedOutput output) {
        Cart cart = new Cart();
        cartService.addOne(cart, koshari.getId());

        PlaceOrderResult.Placed placed = (PlaceOrderResult.Placed) orderService.placeOrder(cart,
                new CheckoutForm(NAME, MOBILE, ADDRESS, "CASH"));

        assertThat(output.getAll()).contains(placed.orderNumber())
                .doesNotContain(NAME, "Fakename", MOBILE, "509876543", ADDRESS, "Fake Street", placed.publicId());
    }

    @Test
    @DisplayName("A refused order logs none of the typed details either")
    void refusedOrderLog(CapturedOutput output) {
        Cart cart = new Cart();
        cartService.addOne(cart, koshari.getId());

        orderService.placeOrder(cart, new CheckoutForm(NAME, "0531234567", ADDRESS, "CASH"));

        assertThat(output.getAll()).doesNotContain(NAME, "Fakename", "0531234567", ADDRESS, "Fake Street");
    }
}
