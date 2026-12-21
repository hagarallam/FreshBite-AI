package com.freshbite.order;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartController;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/**
 * Only a logged-in customer opens checkout or places an order (US4, C-4; research.md R3). Visitors go
 * to the login page and come back with their cart; staff get the 403 page (FR-025).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Checkout needs a customer login: visitors log in and come back with the cart, staff get 403 (US4)")
class CheckoutLoginRequiredTest {

    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");
    private static final String LOGIN_FROM_CHECKOUT = "/login?from=/checkout";
    private static final String TEMPORARY = "Tmp4Ck7Out2Qa";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MutableClock clock;

    private MockHttpSession session;
    private MenuItem koshari;
    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        accounts.deleteAll();
        clock.set(MutableClockConfig.START);
        koshari = dishes.save(new MenuItem("Koshari", "Fake description of Koshari", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
        session = new MockHttpSession();
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    @AfterEach
    void resetClock() {
        clock.set(MutableClockConfig.START); // the clock is shared with other test classes
    }

    // ---- helpers ----

    private void addKoshari(int times) throws Exception {
        for (int i = 0; i < times; i++) {
            mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", koshari.getId().toString()))
                    .andExpect(status().isSeeOther());
        }
    }

    private Map<Long, Integer> cartLines() {
        Cart cart = (Cart) session.getAttribute(CartController.SESSION_CART);
        return cart == null ? Map.of() : cart.lines();
    }

    private int stockOfKoshari() {
        return dishes.findById(koshari.getId()).orElseThrow().getStock();
    }

    private MockHttpServletRequestBuilder placeOrder(String token) {
        return post("/checkout").session(session).with(csrf())
                .param("checkoutToken", token)
                .param("name", "Sara Hassan")
                .param("mobile", "0501234567")
                .param("address", "Villa 12, Al Wasl Road, Dubai")
                .param("paymentMethod", "CASH");
    }

    private static MockHttpServletRequestBuilder fetch(MockHttpServletRequestBuilder request) {
        return request.header("X-Requested-With", "fetch").header("Accept", "application/json");
    }

    private MockHttpServletRequestBuilder login(String password) {
        return post("/login").session(session).with(csrf())
                .param("email", "sara@example.com").param("password", password).param("from", "/checkout");
    }

    private String checkoutPage(RequestPostProcessor... who) throws Exception {
        MockHttpServletRequestBuilder request = get("/checkout").session(session);
        for (RequestPostProcessor processor : who) {
            request = request.with(processor);
        }
        return mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String token(String html) {
        Matcher matcher = TOKEN.matcher(html);
        assertThat(matcher.find()).as("checkout token").isTrue();
        return matcher.group(1);
    }

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private void assertNoOrderAndCartKept() {
        assertThat(orders.count()).as("orders").isZero();
        assertThat(stockOfKoshari()).as("stock").isEqualTo(30);
        assertThat(cartLines()).as("cart").isEqualTo(Map.of(koshari.getId(), 2));
    }

    // ---- visitors ----

    @Nested
    @DisplayName("A visitor (not logged in)")
    class Visitor {

        @Test
        @DisplayName("Opening checkout goes with 303 to the login page, which knows to come back to checkout")
        void pageGoesToLogin() throws Exception {
            addKoshari(2);

            mockMvc.perform(get("/checkout").session(session))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", LOGIN_FROM_CHECKOUT));

            assertThat(cartLines()).isEqualTo(Map.of(koshari.getId(), 2));
        }

        @Test
        @DisplayName("Sending the checkout form (for example an old saved page) goes to the login page: no order, stock and cart unchanged")
        void plainPostGoesToLogin() throws Exception {
            addKoshari(2);

            mockMvc.perform(placeOrder("any-old-token"))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", LOGIN_FROM_CHECKOUT));

            assertNoOrderAndCartKept();
        }

        @Test
        @DisplayName("Sending the checkout form in the background gets 401 with an empty body and no order")
        void backgroundPostGets401() throws Exception {
            addKoshari(2);

            mockMvc.perform(fetch(placeOrder("any-old-token")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().string(""));

            assertNoOrderAndCartKept();
        }

        @Test
        @DisplayName("Without the CSRF token the checkout form is still refused with 403 and no order")
        void csrfStillNeeded() throws Exception {
            addKoshari(2);

            mockMvc.perform(post("/checkout").session(session).param("checkoutToken", "x")
                            .param("name", "Sara Hassan").param("mobile", "0501234567")
                            .param("address", "Villa 12, Al Wasl Road, Dubai").param("paymentMethod", "CASH"))
                    .andExpect(status().isForbidden());

            assertNoOrderAndCartKept();
        }
    }

    // ---- coming back after login or sign-up ----

    @Nested
    @DisplayName("Logging in or signing up from checkout")
    class BackToCheckout {

        @Test
        @DisplayName("After a correct login from checkout: 303 to checkout, and the page shows the same cart")
        void loginComesBack() throws Exception {
            addKoshari(2);

            mockMvc.perform(login(AccountFixtures.PASSWORD))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/checkout"));

            assertThat(cartLines()).isEqualTo(Map.of(koshari.getId(), 2));
            assertThat(checkoutPage()).contains("Koshari");
        }

        @Test
        @DisplayName("Signing up from checkout: 303 to checkout with the cart kept")
        void signUpComesBack() throws Exception {
            addKoshari(2);

            mockMvc.perform(post("/signup").session(session).with(csrf())
                            .param("name", "Omar Said")
                            .param("email", "omar@example.com")
                            .param("mobile", "0551234567")
                            .param("password", "Fresh2026bite")
                            .param("defaultAddress", "Flat 4, Marina, Dubai")
                            .param("from", "/checkout"))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/checkout"));

            assertThat(cartLines()).isEqualTo(Map.of(koshari.getId(), 2));
            assertThat(checkoutPage()).contains("Koshari");
        }

        @Test
        @DisplayName("A customer who must choose a new password does that first and then comes back to checkout with the cart")
        void newPasswordThenCheckout() throws Exception {
            CustomerAccount account = accounts.findById(sara.getId()).orElseThrow();
            account.resetPassword(hasher.hash(TEMPORARY), MutableClockConfig.START.plus(Duration.ofHours(24)));
            accounts.saveAndFlush(account);
            addKoshari(2);

            mockMvc.perform(login(TEMPORARY))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/checkout"));
            mockMvc.perform(get("/checkout").session(session))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/account/new-password"));
            mockMvc.perform(post("/account/new-password").session(session).with(csrf())
                            .param("password", "Brand2026new"))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/checkout"));

            assertThat(cartLines()).isEqualTo(Map.of(koshari.getId(), 2));
            assertThat(checkoutPage()).contains("Koshari");
        }

        @Test
        @DisplayName("A locked account trying to log in from checkout sees \"Too many attempts. Try again in 15 minutes.\" on the login page; the cart is kept")
        void lockedAccount() throws Exception {
            addKoshari(2);
            for (int i = 0; i < 5; i++) {
                mockMvc.perform(login("Wrong2026pass")).andExpect(status().isSeeOther());
            }

            mockMvc.perform(login(AccountFixtures.PASSWORD))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/login"));
            String html = mockMvc.perform(get("/login").session(session))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(html).contains(UserMessages.CUSTOMER_LOGIN_LOCKED)
                    .contains("<input type=\"hidden\" name=\"from\" value=\"/checkout\">");
            mockMvc.perform(get("/checkout").session(session))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", LOGIN_FROM_CHECKOUT));
            assertNoOrderAndCartKept();
        }

        @Test
        @DisplayName("A session that ended before \"Place order\" goes to the login page and no order is created")
        void sessionEnded() throws Exception {
            addKoshari(2);
            mockMvc.perform(login(AccountFixtures.PASSWORD)).andExpect(status().isSeeOther());
            String token = token(checkoutPage());

            // The session ends (timeout or log out in another tab); the browser sends the old form.
            session.invalidate();
            session = new MockHttpSession();
            mockMvc.perform(placeOrder(token))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", LOGIN_FROM_CHECKOUT));

            assertThat(orders.count()).isZero();
            assertThat(stockOfKoshari()).isEqualTo(30);
        }

        @Test
        @DisplayName("A logged-in customer opens checkout and places the order, linked to the account")
        void customerPlacesOrder() throws Exception {
            addKoshari(2);
            String token = token(checkoutPage(customer(sara)));

            mockMvc.perform(placeOrder(token).with(customer(sara))).andExpect(status().isSeeOther());

            assertThat(orders.count()).isEqualTo(1);
            assertThat(orders.findAll().getFirst().getCustomerId()).isEqualTo(sara.getId());
        }
    }

    // ---- staff ----

    @Nested
    @DisplayName("A logged-in staff member")
    class Staff {

        @Test
        @DisplayName("Opening checkout gets the 403 page")
        void pageForbidden() throws Exception {
            addKoshari(2);

            mockMvc.perform(get("/checkout").session(session).with(staff())).andExpect(status().isForbidden());
        }

        @Test
        @DisplayName("Sending the checkout form, plain or in the background, gets 403 and no order")
        void postForbidden() throws Exception {
            addKoshari(2);

            mockMvc.perform(placeOrder("any-old-token").with(staff())).andExpect(status().isForbidden());
            mockMvc.perform(fetch(placeOrder("any-old-token")).with(staff())).andExpect(status().isForbidden());

            assertNoOrderAndCartKept();
        }
    }
}
