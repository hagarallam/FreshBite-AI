package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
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
@DisplayName("Checkout page without JavaScript: plain form posts (F3)")
class CheckoutPageTest {

    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");
    private static final Pattern ORDER_LINK = Pattern.compile("/orders/[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[0-9a-f]{4}-[0-9a-f]{12}");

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

    @Nested
    @DisplayName("The page")
    class ThePage {

        @Test
        @DisplayName("Shows the lines and total, a label for each field, Cash on delivery checked in a Payment fieldset, and a one-time token")
        void markup() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);

            String html = page("/checkout");

            assertThat(html).contains("<h1>Checkout</h1>", "Your order", "2 ×", "Koshari", "65.00 AED", "130.00 AED",
                    "Basbousa", "Total: <strong>160.00 AED</strong>");
            assertThat(html).contains("<label class=\"field__label\" for=\"name\">Name</label>",
                    "<label class=\"field__label\" for=\"mobile\">Mobile number</label>",
                    "<label class=\"field__label\" for=\"address\">Delivery address</label>",
                    "e.g. 0501234567");
            assertThat(html).containsPattern("(?s)<fieldset class=\"pay-choices\">\\s*<legend[^>]*>Payment</legend>.*"
                    + "<input type=\"radio\" name=\"paymentMethod\" value=\"CASH\" checked=\"checked\">.*Cash on delivery.*</fieldset>");
            assertThat(TOKEN.matcher(html).find()).isTrue();
            assertThat(html).contains(">Place order<", "name=\"_csrf\"", "href=\"/cart\"");
        }

        @Test
        @DisplayName("Two payment choices (F4): Cash on delivery, checked, and Card, not checked, with its small text")
        void cashAndCard() throws Exception {
            add(koshari, 1);

            String html = page("/checkout");

            assertThat(Pattern.compile("name=\"paymentMethod\"").matcher(html).results().count()).isEqualTo(2);
            assertThat(html).containsPattern("(?s)value=\"CASH\" checked=\"checked\">.*Cash on delivery.*"
                    + "<input type=\"radio\" name=\"paymentMethod\" value=\"CARD\" aria-describedby=\"pay-card-hint\">"
                    + ".*>Card<.*id=\"pay-card-hint\"");
            assertThat(html).contains("Practice payment page (no real card).");
        }

        @Test
        @DisplayName("Has no card number, expiry or CVC field of any kind")
        void noCardFields() throws Exception {
            add(koshari, 1);

            String html = page("/checkout");

            assertThat(html).doesNotContainPattern("(?i)(name|id|autocomplete)=\"(cc-[^\"]*|card[^\"]*|cvc|cvv)\"");
        }

        @Test
        @DisplayName("An empty cart shows \"Your cart is empty.\" with a way back to the menu, and no form")
        void emptyCart() throws Exception {
            String html = page("/checkout");

            assertThat(html).contains("Your cart is empty.", "Browse the menu")
                    .doesNotContain("data-checkout-form", "Place order");
        }
    }

    @Nested
    @DisplayName("Placing a cash order")
    class Placing {

        @Test
        @DisplayName("A valid cash order answers 303 See Other to its private link (never an #anchor) and empties the cart")
        void placed() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);

            MvcResult result = placeOrder(validForm(token())).andReturn();

            assertThat(result.getResponse().getStatus()).isEqualTo(303);
            String location = result.getResponse().getRedirectedUrl();
            assertThat(location).matches(ORDER_LINK.pattern()).doesNotContain("#");
            assertThat(orders.count()).isEqualTo(1);
            assertThat(cartLines()).isEmpty();
            assertThat(page(location)).contains("160.00 AED", "Received");
        }

        @Test
        @DisplayName("Sending the same form twice places one order; the second post goes to the same order")
        void sameTokenTwice() throws Exception {
            add(koshari, 1);
            String token = token();

            String first = placeOrder(validForm(token)).andExpect(status().isSeeOther()).andReturn()
                    .getResponse().getRedirectedUrl();
            add(basbousa, 1);
            String second = placeOrder(validForm(token)).andExpect(status().isSeeOther()).andReturn()
                    .getResponse().getRedirectedUrl();

            assertThat(second).isEqualTo(first);
            assertThat(orders.count()).isEqualTo(1);
            assertThat(cartLines()).containsOnlyKeys(basbousa.getId());
        }

        @Test
        @DisplayName("An unknown or old token shows the page again and creates nothing")
        void unknownToken() throws Exception {
            add(koshari, 1);

            String html = placeOrder(validForm("not-a-token")).andExpect(status().isOk()).andReturn()
                    .getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(html).contains("data-checkout-form", "value=\"Mona Ahmed\"");
            assertThat(orders.count()).isZero();
            assertThat(cartLines()).containsOnlyKeys(koshari.getId());
        }

        @Test
        @DisplayName("Price or total fields sent by the browser are ignored: prices come from the database")
        void browserPricesIgnored() throws Exception {
            add(koshari, 2);
            add(basbousa, 1);

            placeOrder(validForm(token()).param("total", "1.00").param("price", "0.01").param("unitPrice", "0.01"))
                    .andExpect(status().isSeeOther());

            transaction.executeWithoutResult(s -> {
                CustomerOrder order = orders.findAll().get(0);
                assertThat(order.getTotal()).isEqualByComparingTo("160.00");
                assertThat(order.getLines()).extracting(OrderLine::getUnitPrice)
                        .usingComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                        .containsExactly(new BigDecimal("65.00"), new BigDecimal("30.00"));
            });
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

            String location = placeOrder(validForm(token)).andExpect(status().isSeeOther()).andReturn()
                    .getResponse().getRedirectedUrl();

            transaction.executeWithoutResult(s -> {
                CustomerOrder order = orders.findAll().get(0);
                assertThat(order.getLines()).extracting(OrderLine::getItemName).containsExactly("Koshari");
                assertThat(order.getLines().get(0).getQuantity()).isEqualTo(2);
                assertThat(order.getTotal()).isEqualByComparingTo("130.00");
            });
            assertThat(page(location)).contains("2 ×", "Koshari", "130.00 AED").doesNotContain("Basbousa");
            assertThat(dishes.findById(basbousa.getId()).orElseThrow().getStock()).isEqualTo(20);
        }
    }

    @Nested
    @DisplayName("When it goes wrong")
    class WhenItGoesWrong {

        @Test
        @DisplayName("Wrong fields: each exact message under its field, red-border hooks, typed values kept, focus on the first, no order")
        void fieldErrors() throws Exception {
            add(koshari, 1);

            String html = placeOrder(form(token(), "<b>1", "0531234567", "Vill"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(html).contains(
                    "<p id=\"name-error\" class=\"field__error\" role=\"alert\">Enter your name (2 to 80 characters).</p>",
                    "<p id=\"mobile-error\" class=\"field__error\" role=\"alert\">Enter a UAE mobile number, e.g. 0501234567 or +971501234567.</p>",
                    "<p id=\"address-error\" class=\"field__error\" role=\"alert\">Enter your delivery address (5 to 300 characters).</p>");
            String name = tag(html, "<input id=\"name\"");
            assertThat(name).contains("value=\"&lt;b&gt;1\"", "aria-invalid=\"true\"", "aria-describedby=\"name-error\"",
                    "autofocus");
            assertThat(tag(html, "<input id=\"mobile\"")).contains("value=\"0531234567\"", "aria-invalid=\"true\"",
                    "aria-describedby=\"mobile-hint mobile-error\"").doesNotContain("autofocus");
            assertThat(tag(html, "<textarea id=\"address\"")).contains("aria-invalid=\"true\"",
                    "aria-describedby=\"address-error\"");
            assertThat(html).contains(">Vill</textarea>");
            assertThat(orders.count()).isZero();
            assertThat(cartLines()).containsOnlyKeys(koshari.getId());
        }

        @Test
        @DisplayName("A refused form keeps its one-time token, so correcting it and sending again places the order")
        void correctedAfterErrors() throws Exception {
            add(koshari, 1);
            String token = token();
            placeOrder(form(token, "1", "0501234567", "Villa 12, Dubai")).andExpect(status().isOk());

            placeOrder(validForm(token)).andExpect(status().isSeeOther());

            assertThat(orders.count()).isEqualTo(1);
        }

        @Test
        @DisplayName("A dish sold out since it was added: the line is marked \"Om Ali is no longer available.\" and nothing is ordered")
        void soldOutLine() throws Exception {
            add(omAli, 1);
            add(koshari, 1);
            String token = token();
            setStock(omAli, 0);

            String html = placeOrder(validForm(token)).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            assertThat(line(html, omAli)).contains("is-marked", "Om Ali is no longer available.");
            assertThat(orders.count()).isZero();
            assertThat(dishes.findById(koshari.getId()).orElseThrow().getStock()).isEqualTo(30);
        }

        @Test
        @DisplayName("Fewer portions left than in the cart: the line is marked \"Sorry, only 3 left.\" and nothing is ordered")
        void onlyNLeftLine() throws Exception {
            add(omAli, 5);
            String token = token();
            setStock(omAli, 3);

            String html = placeOrder(validForm(token)).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            assertThat(line(html, omAli)).contains("is-marked", "Sorry, only 3 left.");
            assertThat(html).as("a refused line is left out of the total").contains("Total: <strong>0.00 AED</strong>");
            assertThat(orders.count()).isZero();
            assertThat(cartLines()).containsEntry(omAli.getId(), 5);
        }

        @Test
        @DisplayName("Placing with an empty cart shows \"Your cart is empty.\" and creates nothing")
        void emptyCartPost() throws Exception {
            add(koshari, 1);
            String token = token();
            mockMvc.perform(post("/cart/remove").session(session).with(csrf())
                    .param("dishId", koshari.getId().toString()));

            String html = placeOrder(validForm(token)).andExpect(status().isOk()).andReturn().getResponse()
                    .getContentAsString(StandardCharsets.UTF_8);

            assertThat(html).contains("Your cart is empty.");
            assertThat(orders.count()).isZero();
        }

        @Test
        @DisplayName("An unknown payment method (BITCOIN) is a bad request (400) and creates nothing")
        void unknownPaymentMethod() throws Exception {
            add(koshari, 1);

            placeOrder(form(token(), "Mona Ahmed", "0501234567", "Villa 12, Al Wasl Road, Dubai", "BITCOIN")).andExpect(status().isBadRequest());

            assertThat(orders.count()).isZero();
            assertThat(cartLines()).containsOnlyKeys(koshari.getId());
        }

        @Test
        @DisplayName("Card (F4): 303 to the payment page; the order waits for payment and the cart is emptied")
        void cardGoesToPaymentPage() throws Exception {
            add(koshari, 1);

            String location = placeOrder(cardForm(token()))
                    .andExpect(status().isSeeOther())
                    .andReturn().getResponse().getHeader("Location");

            assertThat(location).matches("/payment/simulated/sim_[0-9a-f-]{36}");
            assertThat(orders.count()).isEqualTo(1);
            assertThat(orders.findAll().getFirst().getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
            assertThat(cartLines()).isEmpty();
        }

        @Test
        @DisplayName("Card, the same form sent twice while waiting for payment: the same payment page, one order")
        void cardTwiceSameToken() throws Exception {
            add(koshari, 1);
            String token = token();

            String first = placeOrder(cardForm(token))
                    .andExpect(status().isSeeOther()).andReturn().getResponse().getHeader("Location");
            String second = placeOrder(cardForm(token))
                    .andExpect(status().isSeeOther()).andReturn().getResponse().getHeader("Location");

            assertThat(second).isEqualTo(first);
            assertThat(orders.count()).isEqualTo(1);
        }

        @Test
        @DisplayName("Without the CSRF token the post is refused (403), nothing is ordered and the cart is unchanged")
        void noCsrf() throws Exception {
            add(koshari, 2);
            String token = token();

            mockMvc.perform(post("/checkout").session(session).param("checkoutToken", token)
                            .param("name", "Mona Ahmed").param("mobile", "0501234567")
                            .param("address", "Villa 12, Dubai").param("paymentMethod", "CASH"))
                    .andExpect(status().isForbidden());

            assertThat(orders.count()).isZero();
            assertThat(cartLines()).containsExactly(Map.entry(koshari.getId(), 2));
        }
    }

    // ---- helpers ----

    private org.springframework.test.web.servlet.ResultActions placeOrder(MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request);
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
        Matcher matcher = TOKEN.matcher(page("/checkout"));
        assertThat(matcher.find()).as("checkout token on the page").isTrue();
        return matcher.group(1);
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

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static String tag(String html, String start) {
        int from = html.indexOf(start);
        assertThat(from).as(start).isNotNegative();
        return html.substring(from, html.indexOf('>', from) + 1);
    }

    private static String line(String html, MenuItem dish) {
        int from = html.lastIndexOf("<li", html.indexOf("id=\"checkout-line-" + dish.getId() + "\""));
        return html.substring(from, html.indexOf("</li>", from));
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
