package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.payment.PaymentService;
import com.freshbite.payment.SimulatedPaymentGateway;

@SpringBootTest
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Logs name the order, never the customer (FR-036, PRI-3)")
class OrderLoggingTest {

    @Autowired
    private CustomerAccountRepository accounts;

    /** Made-up details of the account these orders belong to; the order copies them (C-5). */
    private static final String NAME = "Mona Fakename";
    private static final String MOBILE = "+971509876543";
    private static final String ADDRESS = "Villa 77, Fake Street, Al Barsha, Dubai";

    @Autowired
    private OrderService orderService;

    @Autowired
    private CartService cartService;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private SimulatedPaymentGateway practiceGateway;

    private MenuItem koshari;
    private Long mona;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        mona = AccountFixtures.quickAccount(accounts, "mona.logging@example.com", NAME, MOBILE, ADDRESS).getId();
        koshari = dishes.save(new MenuItem("Koshari", "Fake description", Category.MAINS, new BigDecimal("65.00"), 30,
                true));
    }

    @Test
    @DisplayName("Placing a cash order logs the order number, but not the name, mobile or address")
    void cashOrderLog(CapturedOutput output) {
        Cart cart = new Cart();
        cartService.addOne(cart, koshari.getId());

        PlaceOrderResult.Placed placed = (PlaceOrderResult.Placed) orderService.placeOrder(cart,
                new CheckoutForm(ADDRESS, "CASH"), null, mona);
        assertThat(orders.findByPublicId(placed.publicId()).orElseThrow().getCustomerName()).isEqualTo(NAME);

        assertThat(output.getAll()).contains(placed.orderNumber())
                .doesNotContain(NAME, "Fakename", MOBILE, "509876543", ADDRESS, "Fake Street", placed.publicId());
    }

    @Test
    @DisplayName("A refused order logs none of the typed details either")
    void refusedOrderLog(CapturedOutput output) {
        Cart cart = new Cart();
        cartService.addOne(cart, koshari.getId());

        PlaceOrderResult refused = orderService.placeOrder(cart, new CheckoutForm("Fake", "CASH", true), null, mona);

        assertThat(refused).isInstanceOf(PlaceOrderResult.Refused.class);
        assertThat(output.getAll()).doesNotContain(NAME, "Fakename", MOBILE, "509876543", ADDRESS, "Fake Street");
    }

    @Test
    @DisplayName("Card orders (F4): placing, paying, cancelling and expiring log no name, mobile, address, card number or key")
    void cardOrderLog(CapturedOutput output) {
        PlaceOrderResult.Placed paid = placeCard();
        CustomerOrder paidOrder = orders.findByPublicId(paid.publicId()).orElseThrow();
        practiceGateway.markPaidByVisitor(paidOrder.getStripeSessionId());
        paymentService.confirmReturn(paidOrder.getStripeSessionId());

        PlaceOrderResult.Placed cancelled = placeCard();
        paymentService.cancelByCustomer(cancelled.publicId());

        PlaceOrderResult.Placed expired = placeCard();
        CustomerOrder expiredOrder = orders.findByPublicId(expired.publicId()).orElseThrow();
        paymentService.cancelExpiredUnpaid(expiredOrder.getCreatedAt().plus(Duration.ofMinutes(31)));

        assertThat(output.getAll()).contains(paid.orderNumber(), cancelled.orderNumber(), expired.orderNumber())
                .doesNotContain(NAME, "Fakename", MOBILE, "509876543", ADDRESS, "Fake Street", "4242", "sk_test",
                        paid.publicId(), cancelled.publicId(), expired.publicId());
    }

    private PlaceOrderResult.Placed placeCard() {
        Cart cart = new Cart();
        cartService.addOne(cart, koshari.getId());
        return (PlaceOrderResult.Placed) orderService.placeOrder(cart, new CheckoutForm(ADDRESS, "CARD"),
                "http://localhost", mona);
    }
}
