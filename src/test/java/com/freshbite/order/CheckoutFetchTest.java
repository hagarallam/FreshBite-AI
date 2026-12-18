package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.freshbite.cart.Cart;
import com.freshbite.cart.CartController;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Checkout with JavaScript: Place order sent in the background, JSON answers (F3)")
class CheckoutFetchTest {

    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private TransactionTemplate transaction;

    private MockHttpSession session;
    private MenuItem koshari;
    private MenuItem basbousa;
    private MenuItem omAli;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        koshari = save("Koshari", "65.00", 30);
        basbousa = save("Basbousa", "30.00", 20);
        omAli = save("Om Ali", "35.00", 5);
        session = new MockHttpSession();
    }

    @Test
    @DisplayName("A valid cash order answers 200 {ok: true, redirect: /orders/...} and empties the cart")
    void placed() throws Exception {
        add(koshari, 2);
        add(basbousa, 1);

        send(validForm(token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.redirect").value(org.hamcrest.Matchers.matchesPattern(
                        "/orders/[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[0-9a-f]{4}-[0-9a-f]{12}")));

        assertThat(orders.count()).isEqualTo(1);
        assertThat(cartLines()).isEmpty();
    }

    @Test
    @DisplayName("Card (F4): 200 {ok: true, redirect} to the payment page; the order waits for payment")
    void cardPlaced() throws Exception {
        add(koshari, 2);

        send(cardForm(token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.redirect").value(org.hamcrest.Matchers.matchesPattern(
                        "/payment/simulated/sim_[0-9a-f-]{36}")));

        assertThat(orders.count()).isEqualTo(1);
        assertThat(orders.findAll().getFirst().getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        assertThat(cartLines()).isEmpty();
    }

    @Test
    @DisplayName("Card, the same token twice while waiting for payment: the same payment page, one order")
    void cardTwiceSameToken() throws Exception {
        add(koshari, 1);
        String token = token();

        String first = send(cardForm(token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String second = send(cardForm(token)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(second).isEqualTo(first).contains("/payment/simulated/sim_");
        assertThat(orders.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Wrong fields answer 422 with the exact message for each field, and no order")
    void fieldErrors() throws Exception {
        add(koshari, 1);

        String body = send(form(token(), "1", "0531234567", "Vill"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.fieldErrors.name").value("Enter your name (2 to 80 characters)."))
                .andExpect(jsonPath("$.fieldErrors.mobile")
                        .value("Enter a UAE mobile number, e.g. 0501234567 or +971501234567."))
                .andExpect(jsonPath("$.fieldErrors.address").value("Enter your delivery address (5 to 300 characters)."))
                .andExpect(jsonPath("$.message").value("Enter your name (2 to 80 characters)."))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).doesNotContain("\"redirect\":\"/orders");
        assertThat(orders.count()).isZero();
        assertThat(cartLines()).containsOnlyKeys(koshari.getId());
    }

    @Test
    @DisplayName("A refused line answers 422 with lineErrors [{dishId, message}] in the exact words, and no order")
    void lineErrors() throws Exception {
        add(omAli, 5);
        add(basbousa, 1);
        String token = token();
        setStock(omAli, 3);
        setStock(basbousa, 0);

        send(validForm(token))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.lineErrors[0].dishId").value(omAli.getId()))
                .andExpect(jsonPath("$.lineErrors[0].message").value("Sorry, only 3 left."))
                .andExpect(jsonPath("$.lineErrors[1].dishId").value(basbousa.getId()))
                .andExpect(jsonPath("$.lineErrors[1].message").value("Basbousa is no longer available."))
                .andExpect(jsonPath("$.cart.totalText").value("0.00 AED"))
                .andExpect(jsonPath("$.cart.itemCount").value(0))
                .andExpect(jsonPath("$.cart.label").value("Cart: 0 items · 0.00 AED"));

        assertThat(orders.count()).isZero();
        assertThat(dishes.findById(omAli.getId()).orElseThrow().getStock()).isEqualTo(3);
    }

    @Test
    @DisplayName("An empty cart answers 422 with cartEmpty: true and \"Your cart is empty.\"")
    void emptyCart() throws Exception {
        String token = token();

        send(validForm(token))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.cartEmpty").value(true))
                .andExpect(jsonPath("$.message").value("Your cart is empty."));

        assertThat(orders.count()).isZero();
    }

    @Test
    @DisplayName("Sending the same form twice gives the same redirect and one order")
    void sameTokenTwice() throws Exception {
        add(koshari, 1);
        String token = token();

        String first = send(validForm(token)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        String second = send(validForm(token)).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertThat(second).isEqualTo(first);
        assertThat(orders.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("An unknown or old token answers 422 telling the page to load /checkout again, and creates nothing")
    void unknownToken() throws Exception {
        add(koshari, 1);

        send(validForm("not-a-token"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.redirect").value("/checkout"));

        assertThat(orders.count()).isZero();
    }

    @Test
    @DisplayName("Without the CSRF token the background post is refused (403) and nothing is ordered")
    void noCsrf() throws Exception {
        add(koshari, 1);
        String token = token();

        mockMvc.perform(post("/checkout").session(session).header("X-Requested-With", "fetch")
                        .accept("application/json").param("checkoutToken", token).param("name", "Mona Ahmed")
                        .param("mobile", "0501234567").param("address", "Villa 12, Dubai")
                        .param("paymentMethod", "CASH"))
                .andExpect(status().isForbidden());

        assertThat(orders.count()).isZero();
        assertThat(cartLines()).containsOnlyKeys(koshari.getId());
    }

    @Test
    @DisplayName("The JSON answers never contain technical details (exception names, SQL or stack traces)")
    void noTechnicalDetails() throws Exception {
        add(koshari, 1);
        String token = token();
        StringBuilder bodies = new StringBuilder();
        bodies.append(send(form(token, "1", "1", "1")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        setStock(koshari, 0);
        bodies.append(send(validForm(token)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        bodies.append(send(validForm("x")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));

        assertThat(bodies.toString()).doesNotContainIgnoringCase("exception")
                .doesNotContainIgnoringCase("sql")
                .doesNotContain("at com.", "at org.", "trace");
    }

    @Test
    @DisplayName("The cart changed in another tab after opening checkout: the order is the cart as it is at Place order")
    void cartChangedAfterOpeningCheckout() throws Exception {
        add(koshari, 1);
        add(basbousa, 1);
        String token = token();
        add(koshari, 1);
        mockMvc.perform(post("/cart/remove").session(session).with(csrf())
                .param("dishId", basbousa.getId().toString()));

        send(validForm(token)).andExpect(status().isOk());

        transaction.executeWithoutResult(s -> {
            CustomerOrder order = orders.findAll().get(0);
            assertThat(order.getLines()).extracting(OrderLine::getItemName).containsExactly("Koshari");
            assertThat(order.getLines().get(0).getQuantity()).isEqualTo(2);
            assertThat(order.getTotal()).isEqualByComparingTo("130.00");
        });
    }

    // ---- helpers ----

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header("X-Requested-With", "fetch").accept("application/json"));
    }

    private MockHttpServletRequestBuilder validForm(String token) {
        return form(token, "Mona Ahmed", "0501234567", "Villa 12, Al Wasl Road, Dubai");
    }

    private MockHttpServletRequestBuilder form(String token, String name, String mobile, String address) {
        return form(token, name, mobile, address, "CASH");
    }

    /** The valid details with Card chosen (F4). */
    private MockHttpServletRequestBuilder cardForm(String token) {
        return form(token, "Mona Ahmed", "0501234567", "Villa 12, Al Wasl Road, Dubai", "CARD");
    }

    private MockHttpServletRequestBuilder form(String token, String name, String mobile, String address,
            String paymentMethod) {
        return post("/checkout").session(session).with(csrf())
                .param("checkoutToken", token)
                .param("name", name)
                .param("mobile", mobile)
                .param("address", address)
                .param("paymentMethod", paymentMethod);
    }

    private String token() throws Exception {
        String html = mockMvc.perform(get("/checkout").session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Matcher matcher = TOKEN.matcher(html);
        if (matcher.find()) {
            return matcher.group(1);
        }
        // An empty cart has no form; a token is still issued for the session.
        return CheckoutTokens.of(session).issue();
    }

    private void add(MenuItem dish, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", dish.getId().toString()))
                    .andExpect(status().isFound());
        }
    }

    private Map<Long, Integer> cartLines() {
        Cart cart = (Cart) session.getAttribute(CartController.SESSION_CART);
        return cart == null ? Map.of() : cart.lines();
    }

    private void setStock(MenuItem dish, int stock) {
        MenuItem fresh = dishes.findById(dish.getId()).orElseThrow();
        fresh.setStock(stock);
        dishes.save(fresh);
    }

    private MenuItem save(String name, String price, int stock) {
        return dishes.save(new MenuItem(name, "Fake description of " + name, Category.MAINS, new BigDecimal(price),
                stock, true));
    }
}
