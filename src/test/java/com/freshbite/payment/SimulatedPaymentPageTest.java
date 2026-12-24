package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Practice payment page, used when no Stripe key is set (F4, research.md R11)")
class SimulatedPaymentPageTest {

    @Autowired
    private CustomerAccountRepository accounts;

    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private SimulatedPaymentGateway gateway;

    private MockHttpSession session;
    private MenuItem koshari;
    private MenuItem basbousa;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        koshari = save("Koshari", "65.00", 30);
        basbousa = save("Basbousa", "30.00", 20);
        session = AccountFixtures.buyerSession(accounts); // checkout needs a login (C-4)
    }

    @Test
    @DisplayName("The checkout says the card choice goes to a practice page")
    void cardHint() throws Exception {
        add(koshari);

        assertThat(page("/checkout")).contains("value=\"CARD\"", "Practice payment page (no real card).")
                .doesNotContain("Pay securely on Stripe's page.");
    }

    @Test
    @DisplayName("The page shows the banner, the order number, 160.00 AED and the two buttons, and no input but the CSRF token")
    void markup() throws Exception {
        String location = placeCard();
        CustomerOrder order = onlyOrder();

        String html = page(location);

        assertThat(html.replaceAll("<[^>]+>", "")).contains("Pay for order " + order.getOrderNumber());
        assertThat(html).contains("Practice payment: no real money is taken.", "160.00 AED", "Pay 160.00 AED (practice)",
                "Cancel payment", "name=\"robots\" content=\"noindex\"");
        // Only the page itself: the logged-in header has its own Log out forms (checkout needs a login, C-4).
        String main = html.substring(html.indexOf("<main"), html.indexOf("</main>"));
        assertThat(Pattern.compile("<input").matcher(main).results().count()).isEqualTo(2);
        assertThat(Pattern.compile("<input type=\"hidden\" name=\"_csrf\"").matcher(main).results().count())
                .isEqualTo(2);
        assertThat(html).doesNotContainPattern("<textarea|<select");
    }

    @Test
    @DisplayName("Pay → /payment/return → the order link; the order is Received and paid")
    void pay() throws Exception {
        String location = placeCard();
        String sessionId = location.substring(location.lastIndexOf('/') + 1);

        String back = mockMvc.perform(post(location + "/pay").session(session).with(csrf()))
                .andExpect(status().isSeeOther())
                .andReturn().getResponse().getHeader("Location");
        assertThat(back).isEqualTo("/payment/return?session_id=" + sessionId);

        String orderLink = mockMvc.perform(get(back).session(session))
                .andExpect(status().isSeeOther())
                .andReturn().getResponse().getHeader("Location");
        CustomerOrder order = onlyOrder();
        assertThat(orderLink).isEqualTo("/orders/" + order.getPublicId());
        assertThat(order.getStatus()).isEqualTo(OrderStatus.NEW);
        assertThat(order.isPaid()).isTrue();
        assertThat(page(orderLink)).contains("Paid");
    }

    @Test
    @DisplayName("Pay without the CSRF token: 403 and not paid")
    void payWithoutCsrf() throws Exception {
        String location = placeCard();

        mockMvc.perform(post(location + "/pay").session(session)).andExpect(status().isForbidden());

        assertThat(onlyOrder().isPaid()).isFalse();
    }

    @Test
    @DisplayName("Cancel → /payment/cancel → the checkout with \"Payment failed…\"; the order is cancelled")
    void cancel() throws Exception {
        String location = placeCard();
        CustomerOrder order = onlyOrder();

        String cancel = mockMvc.perform(post(location + "/cancel").session(session).with(csrf()))
                .andExpect(status().isSeeOther())
                .andReturn().getResponse().getHeader("Location");
        assertThat(cancel).isEqualTo("/payment/cancel?order=" + order.getPublicId());

        MvcResult result = mockMvc.perform(get(cancel).session(session))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/checkout"))
                .andReturn();
        String checkout = mockMvc.perform(get("/checkout").session(session).flashAttrs(result.getFlashMap()))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(checkout).contains("Payment failed. Try another card or choose cash on delivery.");
        assertThat(onlyOrder().getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("After expiry, the page and Pay show \"We could not confirm your payment.\" and the order is not paid")
    void expired() throws Exception {
        String location = placeCard();
        String sessionId = location.substring(location.lastIndexOf('/') + 1);
        gateway.expire(sessionId);

        assertThat(page(location)).contains("We could not confirm your payment.")
                .doesNotContain("Pay 160.00 AED (practice)");
        String paid = mockMvc.perform(post(location + "/pay").session(session).with(csrf()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(paid).contains("We could not confirm your payment.");
        assertThat(onlyOrder().isPaid()).isFalse();
    }

    @Test
    @DisplayName("An unknown or already used practice session shows the not-confirmed page and cannot be paid")
    void unknownOrUsed() throws Exception {
        assertThat(page("/payment/simulated/sim_unknown")).contains("We could not confirm your payment.");
        mockMvc.perform(post("/payment/simulated/sim_unknown/pay").with(csrf())).andExpect(status().isOk());
        mockMvc.perform(post("/payment/simulated/sim_unknown/cancel").with(csrf())).andExpect(status().isOk());

        String location = placeCard();
        mockMvc.perform(post(location + "/pay").session(session).with(csrf())).andExpect(status().isSeeOther());
        assertThat(page(location)).contains("We could not confirm your payment.");
    }

    // ---- helpers ----

    /** 2 Koshari + 1 Basbousa by card; returns the practice page address. */
    private String placeCard() throws Exception {
        add(koshari);
        add(koshari);
        add(basbousa);
        Matcher matcher = TOKEN.matcher(page("/checkout"));
        assertThat(matcher.find()).isTrue();
        String location = mockMvc.perform(post("/checkout").session(session).with(csrf())
                        .param("checkoutToken", matcher.group(1))
                        .param("name", "Mona Ahmed")
                        .param("mobile", "0501234567")
                        .param("address", "Villa 12, Al Wasl Road, Dubai")
                        .param("paymentMethod", "CARD"))
                .andExpect(status().isSeeOther())
                .andReturn().getResponse().getHeader("Location");
        assertThat(location).matches("/payment/simulated/sim_[0-9a-f-]{36}");
        return location;
    }

    private CustomerOrder onlyOrder() {
        assertThat(orders.count()).isEqualTo(1);
        return orders.findAll().getFirst();
    }

    private void add(MenuItem dish) throws Exception {
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", dish.getId().toString()))
                .andExpect(status().isSeeOther());
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private MenuItem save(String name, String price, int stock) {
        return dishes.save(new MenuItem(name, "Fake description of " + name, Category.MAINS, new BigDecimal(price),
                stock, true));
    }
}
