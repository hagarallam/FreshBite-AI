package com.freshbite.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.FlashMap;

import com.freshbite.account.AccountFixtures;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartController;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.OrderStatus;

@DisplayName("Payment return, cancel and Back pages (F4)")
class PaymentPageTest extends CardOrderTestBase {

    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");
    private static final String NOT_CONFIRMED = "We could not confirm your payment.";
    private static final String FAILED = "Payment failed. Try another card or choose cash on delivery.";

    @Autowired
    private MockMvc mockMvc;

    /** The address typed for the card orders here: not the buyer's default, so a refill can be told apart. */
    private static final String ORDER_ADDRESS = "Office 5, Bay Square, Business Bay, Dubai";

    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        session = AccountFixtures.buyerSession(accounts); // checkout needs a login (C-4)
    }

    @Nested
    @DisplayName("Back from the payment page: GET /payment/return")
    class Return {

        @Test
        @DisplayName("Paid: 303 to the private order link, which shows Received and Paid")
        void paid() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();
            gateway.answer(order.getStripeSessionId(), ProviderStatus.PAID);

            String location = returnFrom(order.getStripeSessionId(), session)
                    .andExpect(status().isSeeOther())
                    .andReturn().getResponse().getHeader("Location");

            assertThat(location).isEqualTo("/orders/" + order.getId());
            String page = page(location, session, null);
            assertThat(page).contains(">Received<", "Paid").doesNotContain("Not paid");
            assertThat(session.getAttribute(PendingCardOrder.SESSION_ATTRIBUTE)).isNull();
        }

        @Test
        @DisplayName("Not paid, same browser: 303 to the order with \"We could not confirm your payment.\"; the order keeps waiting")
        void notPaidSameBrowser() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();

            MvcResult result = returnFrom(order.getStripeSessionId(), session)
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/orders/" + order.getId()))
                    .andReturn();

            String page = page("/orders/" + order.getId(), session, result.getFlashMap());
            assertThat(page).contains(NOT_CONFIRMED, "Waiting for payment", "Not paid");
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        }

        @Test
        @DisplayName("Not paid, another browser: 200 \"Payment not confirmed\" page, no redirect, no order data")
        void notPaidOtherBrowser() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();

            String body = returnFrom(order.getStripeSessionId(), new MockHttpSession())
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist("Location"))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(body).contains("<h1>Payment not confirmed</h1>", NOT_CONFIRMED, "Back to the menu",
                    "name=\"robots\" content=\"noindex\"");
            assertThat(body).doesNotContain(order.getOrderNumber(), order.getPublicId(), NAME, ORDER_ADDRESS, "160.00");
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        }

        @Test
        @DisplayName("Paid, another browser (the session timed out while paying): 303 to the order")
        void paidOtherBrowser() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();
            gateway.answer(order.getStripeSessionId(), ProviderStatus.PAID);

            returnFrom(order.getStripeSessionId(), new MockHttpSession())
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/orders/" + order.getId()));
        }

        @Test
        @DisplayName("An unknown session_id=cs_test_fake shows the not-confirmed page and changes nothing")
        void unknownSession() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();

            String body = returnFrom("cs_test_fake", session).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            mockMvc.perform(get("/payment/return")).andExpect(status().isOk());

            assertThat(body).contains(NOT_CONFIRMED);
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
            assertThat(order(order.getPublicId()).isPaid()).isFalse();
        }

        @Test
        @DisplayName("An order waiting for payment shows \"Waiting for payment\" on its page")
        void awaitingPage() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();

            assertThat(page("/orders/" + order.getId(), new MockHttpSession(), null))
                    .contains("Waiting for payment", "Waiting for your payment.");
        }
    }

    @Nested
    @DisplayName("Cancel on the payment page: GET /payment/cancel")
    class CancelPage {

        @Test
        @DisplayName("303 to /checkout: \"Payment failed…\", the order's address filled in (name and mobile shown from the account), the cart refilled, the order cancelled")
        void cancelled() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();

            MvcResult result = mockMvc.perform(get("/payment/cancel").param("order", String.valueOf(order.getId())).session(session))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/checkout"))
                    .andReturn();

            assertThat(cartLines(session)).isEqualTo(Map.of(koshari.getId(), 2, basbousa.getId(), 1));
            String checkout = page("/checkout", session, result.getFlashMap());
            assertThat(checkout).contains(FAILED, "role=\"alert\"");
            assertThat(checkout).contains(">" + ORDER_ADDRESS + "</textarea>", ">" + NAME + "<", ">" + MOBILE_STORED + "<")
                    .doesNotContain("name=\"name\"", "name=\"mobile\"");
            assertThat(checkout).contains("Total: <strong>160.00 AED</strong>");
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(stockOf(koshari)).isEqualTo(30);
            assertThat(session.getAttribute(PendingCardOrder.SESSION_ATTRIBUTE)).isNull();
        }

        @Test
        @DisplayName("A cancel from another browser: the order is cancelled, but that browser's cart is untouched and no details are shown")
        void otherBrowser() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();
            // Another customer's browser (only customers open checkout since C-4), with other details.
            MockHttpSession stranger = new MockHttpSession();
            AccountFixtures.logIn(stranger, AccountFixtures.quickAccount(accounts, "stranger@example.com",
                    "Omar Said", "Flat 4, Marina Walk, Dubai"));

            MvcResult result = mockMvc.perform(get("/payment/cancel").param("order", String.valueOf(order.getId())).session(stranger))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/checkout"))
                    .andReturn();

            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(cartLines(stranger)).isEmpty();
            String checkout = page("/checkout", stranger, result.getFlashMap());
            assertThat(checkout).contains(FAILED, "Your cart is empty.").doesNotContain(NAME, ORDER_ADDRESS);
        }

        @Test
        @DisplayName("An unknown or malformed order is 404 \"Order not found.\"")
        void unknownOrder() throws Exception {
            mockMvc.perform(get("/payment/cancel").param("order", "6f1c2b0e-8f2a-4c1e-9b7d-3a5e2d1c0b9a"))
                    .andExpect(status().isNotFound());
            String body = mockMvc.perform(get("/payment/cancel").param("order", "999999999"))
                    .andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            mockMvc.perform(get("/payment/cancel")).andExpect(status().isNotFound());

            assertThat(body).contains("Order not found.");
        }

        @Test
        @DisplayName("An order already paid or already cancelled: 303 to its page, nothing changed")
        void notPending() throws Exception {
            CustomerOrder paid = placeCardOrderInBrowser();
            gateway.answer(paid.getStripeSessionId(), ProviderStatus.PAID);
            paymentService.confirmReturn(paid.getStripeSessionId());

            mockMvc.perform(get("/payment/cancel").param("order", String.valueOf(paid.getId())).session(session))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/orders/" + paid.getId()));

            assertThat(order(paid.getPublicId()).getStatus()).isEqualTo(OrderStatus.NEW);
            assertThat(stockOf(koshari)).isEqualTo(28);
        }

        @Test
        @DisplayName("Provider unreachable on cancel: 303 to the order, which keeps waiting")
        void unreachable() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();
            gateway.unavailable(true);

            mockMvc.perform(get("/payment/cancel").param("order", String.valueOf(order.getId())).session(session))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/orders/" + order.getId()));

            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        }

        @Test
        @DisplayName("After a failed payment, a new cash order goes through (plain form and fetch)")
        void cashAfterFailure() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();
            mockMvc.perform(get("/payment/cancel").param("order", String.valueOf(order.getId())).session(session))
                    .andExpect(status().isSeeOther());

            String location = mockMvc.perform(checkoutPost("CASH", token(session), session))
                    .andExpect(status().isSeeOther())
                    .andReturn().getResponse().getHeader("Location");
            assertThat(location).startsWith("/orders/");

            add(koshari, 1, session);
            String json = mockMvc.perform(checkoutPost("CASH", token(session), session)
                            .header("X-Requested-With", "fetch").accept("application/json"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(json).contains("\"ok\":true", "\"redirect\":\"/orders/");
        }
    }

    @Test
    @DisplayName("After a cancelled card payment only the order's address comes back; the account's default address is not changed (US5)")
    void refillAddressOnly() throws Exception {
        CustomerOrder order = placeCardOrderInBrowser();
        MvcResult result = mockMvc.perform(get("/payment/cancel").param("order", String.valueOf(order.getId())).session(session))
                .andExpect(status().isSeeOther())
                .andReturn();

        String checkout = page("/checkout", session, result.getFlashMap());

        assertThat(checkout).containsPattern("(?s)<textarea id=\"address\"[^>]*>" + ORDER_ADDRESS + "</textarea>")
                .doesNotContain(">" + AccountFixtures.ADDRESS + "</textarea>")
                .doesNotContain("name=\"name\"", "name=\"mobile\"");
        assertThat(accounts.findByEmail(AccountFixtures.BUYER_EMAIL).orElseThrow().getDefaultAddress())
                .isEqualTo(AccountFixtures.ADDRESS);
    }

    @Nested
    @DisplayName("Browser Back to the checkout")
    class Back {

        @Test
        @DisplayName("GET /checkout with this browser's unpaid card order: \"Payment failed…\", the order cancelled, the cart refilled")
        void backCancels() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();

            String checkout = page("/checkout", session, null);

            assertThat(checkout).contains(FAILED, ">" + ORDER_ADDRESS + "</textarea>");
            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(cartLines(session)).isEqualTo(Map.of(koshari.getId(), 2, basbousa.getId(), 1));
            assertThat(gateway.expired()).containsExactly(order.getStripeSessionId());
            assertThat(session.getAttribute(PendingCardOrder.SESSION_ATTRIBUTE)).isNull();
        }

        @Test
        @DisplayName("Back after the payment went through: 303 to the paid order, nothing cancelled")
        void backAfterPaid() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();
            gateway.answer(order.getStripeSessionId(), ProviderStatus.PAID);

            mockMvc.perform(get("/checkout").session(session))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/orders/" + order.getId()));

            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.NEW);
        }

        @Test
        @DisplayName("The menu and the cart page leave a waiting card order alone")
        void otherPagesLeaveItAlone() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();

            page("/", session, null);
            page("/cart", session, null);

            assertThat(order(order.getPublicId()).getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
            assertThat(session.getAttribute(PendingCardOrder.SESSION_ATTRIBUTE)).isEqualTo(order.getId());
        }
    }

    @Nested
    @DisplayName("Placing a card order")
    class Placing {

        @Test
        @DisplayName("Plain form: 303 to the provider's page; the browser remembers its waiting order")
        void plain() throws Exception {
            CustomerOrder order = placeCardOrderInBrowser();

            assertThat(order.getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
            assertThat(session.getAttribute(PendingCardOrder.SESSION_ATTRIBUTE)).isEqualTo(order.getId());
            assertThat(cartLines(session)).isEmpty();
        }

        @Test
        @DisplayName("Provider unreachable, plain form: 200 page with the alert, no order, stock unchanged, cart kept")
        void unavailablePlain() throws Exception {
            addOrder(session);
            gateway.unavailable(true);

            String body = mockMvc.perform(checkoutPost("CARD", token(session), session))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(body).contains("Card payment is unavailable right now. Please choose cash on delivery.",
                    "role=\"alert\"", ">" + ORDER_ADDRESS + "</textarea>");
            assertThat(orders.count()).isZero();
            assertThat(stockOf(koshari)).isEqualTo(30);
            assertThat(cartLines(session)).isEqualTo(Map.of(koshari.getId(), 2, basbousa.getId(), 1));
        }

        @Test
        @DisplayName("Provider unreachable, with JavaScript: 503 {ok: false, message}, no order, cart kept")
        void unavailableFetch() throws Exception {
            addOrder(session);
            gateway.unavailable(true);

            String json = mockMvc.perform(checkoutPost("CARD", token(session), session)
                            .header("X-Requested-With", "fetch").accept("application/json"))
                    .andExpect(status().isServiceUnavailable())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(json).contains("\"ok\":false",
                    "\"message\":\"Card payment is unavailable right now. Please choose cash on delivery.\"");
            assertThat(orders.count()).isZero();
            assertThat(cartLines(session)).isEqualTo(Map.of(koshari.getId(), 2, basbousa.getId(), 1));
        }

        @Test
        @DisplayName("After \"unavailable\" the same token can be used again, for example with cash")
        void tokenReleased() throws Exception {
            addOrder(session);
            String token = token(session);
            gateway.unavailable(true);
            mockMvc.perform(checkoutPost("CARD", token, session)).andExpect(status().isOk());
            gateway.unavailable(false);

            mockMvc.perform(checkoutPost("CASH", token, session)).andExpect(status().isSeeOther());

            assertThat(orders.count()).isEqualTo(1);
        }
    }

    // ---- helpers ----

    /** 2 Koshari + 1 Basbousa by card through the plain form; returns the order as stored. */
    private CustomerOrder placeCardOrderInBrowser() throws Exception {
        addOrder(session);
        String location = mockMvc.perform(checkoutPost("CARD", token(session), session))
                .andExpect(status().isSeeOther())
                .andReturn().getResponse().getHeader("Location");
        assertThat(location).startsWith(FakePaymentGateway.REDIRECT_PREFIX);
        Long orderId = (Long) session.getAttribute(PendingCardOrder.SESSION_ATTRIBUTE);
        CustomerOrder order = order(orderId);
        assertThat(location).isEqualTo(FakePaymentGateway.REDIRECT_PREFIX + order.getStripeSessionId());
        return order;
    }

    private void addOrder(MockHttpSession browser) throws Exception {
        add(koshari, 2, browser);
        add(basbousa, 1, browser);
    }

    private void add(com.freshbite.menu.MenuItem dish, int times, MockHttpSession browser) throws Exception {
        for (int i = 0; i < times; i++) {
            mockMvc.perform(post("/cart/add").session(browser).with(csrf()).param("dishId", dish.getId().toString()))
                    .andExpect(status().isSeeOther());
        }
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder checkoutPost(String method,
            String token, MockHttpSession browser) {
        return post("/checkout").session(browser).with(csrf())
                .param("checkoutToken", token)
                .param("address", ORDER_ADDRESS)
                .param("paymentMethod", method);
    }

    private org.springframework.test.web.servlet.ResultActions returnFrom(String sessionId, MockHttpSession browser)
            throws Exception {
        return mockMvc.perform(get("/payment/return").param("session_id", sessionId).session(browser));
    }

    private String token(MockHttpSession browser) throws Exception {
        Matcher matcher = TOKEN.matcher(page("/checkout", browser, null));
        assertThat(matcher.find()).as("checkout token on the page").isTrue();
        return matcher.group(1);
    }

    private String page(String path, MockHttpSession browser, FlashMap flash) throws Exception {
        var request = get(path).session(browser);
        if (flash != null) {
            request.flashAttrs(flash);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static Map<Long, Integer> cartLines(MockHttpSession browser) {
        Cart cart = (Cart) browser.getAttribute(CartController.SESSION_CART);
        return cart == null ? Map.of() : cart.lines();
    }
}
