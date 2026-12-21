package com.freshbite.order;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.support.MutableClockConfig;

/**
 * Checkout for a logged-in customer (F6 US3; research.md R9). Since C-4 (006 US4) a visitor never
 * reaches the checkout page or places an order: see also CheckoutLoginRequiredTest.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Checkout is filled in for a logged-in customer and the order is linked to the account; visitors are sent to log in (F6, US4)")
class CheckoutAccountTest {

    private static final Pattern TOKEN = Pattern.compile("name=\"checkoutToken\" value=\"([^\"]+)\"");
    private static final String OFFICE = "Office 5, Bay Square, Business Bay, Dubai";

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

    private MockHttpSession session;
    private MenuItem koshari;
    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        dishes.deleteAll();
        accounts.deleteAll();
        koshari = dishes.save(new MenuItem("Koshari", "Fake description of Koshari", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
        session = new MockHttpSession();
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    private RequestPostProcessor asSara() {
        return customer(sara);
    }

    private void addKoshari() throws Exception {
        mockMvc.perform(post("/cart/add").session(session).with(csrf()).param("dishId", koshari.getId().toString()))
                .andExpect(status().isSeeOther());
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

    private MockHttpServletRequestBuilder form(String token, String address, String paymentMethod) {
        return post("/checkout").session(session).with(csrf())
                .param("checkoutToken", token)
                .param("name", "Sara Hassan")
                .param("mobile", "0501234567")
                .param("address", address)
                .param("paymentMethod", paymentMethod);
    }

    private static MockHttpServletRequestBuilder fetch(MockHttpServletRequestBuilder request) {
        return request.header("X-Requested-With", "fetch").header("Accept", "application/json");
    }

    /** The part of the page from the first {@code start} up to the next {@code end}. */
    private static String between(String html, String start, String end) {
        int from = html.indexOf(start);
        assertThat(from).as(start).isNotNegative();
        int to = html.indexOf(end, from);
        assertThat(to).as(end + " after " + start).isGreaterThan(from);
        return html.substring(from, to);
    }

    private CustomerOrder onlyOrder() {
        assertThat(orders.count()).isEqualTo(1);
        return orders.findAll().getFirst();
    }

    @Nested
    @DisplayName("The checkout page")
    class ThePage {

        @Test
        @DisplayName("\"Delivering to\" shows the account's name and mobile with a \"Change in My account\" link; the address is filled in and Cash on delivery chosen (US5)")
        void deliveringTo() throws Exception {
            addKoshari();

            String html = checkoutPage(asSara());
            String card = between(html, "data-delivering-to", "</section>");

            assertThat(html).contains(">Delivering to</h2>");
            assertThat(card).contains(">Sara Hassan<", ">+971501234567<")
                    .containsPattern("<a[^>]*href=\"/account\"[^>]*>Change in My account</a>");
            assertThat(html).containsPattern("(?s)<textarea id=\"address\"[^>]*>Villa 12, Al Wasl Road, Dubai</textarea>")
                    .containsPattern("<input type=\"radio\" name=\"paymentMethod\" value=\"CASH\" checked=\"checked\">")
                    .doesNotContain("Have an account?");
        }

        @Test
        @DisplayName("There are no name or mobile input boxes on the page (C-5)")
        void noNameOrMobileInputs() throws Exception {
            addKoshari();

            String html = checkoutPage(asSara());

            assertThat(html).doesNotContain("name=\"name\"").doesNotContain("name=\"mobile\"")
                    .doesNotContain("id=\"name\"").doesNotContain("id=\"mobile\"")
                    .doesNotContainPattern("<label[^>]*for=\"(name|mobile)\"");
        }

        @Test
        @DisplayName("With a default address there is no \"Save as my default address\" checkbox")
        void noCheckboxWithDefaultAddress() throws Exception {
            addKoshari();

            String html = checkoutPage(asSara());

            assertThat(html).doesNotContain("saveAddress").doesNotContain("Save as my default address");
        }

        @Test
        @DisplayName("Without a default address the field is empty and \"Save as my default address\" is shown, ticked, with its label")
        void noDefaultAddress() throws Exception {
            CustomerAccount omar = new AccountFixtures(accounts, hasher).account("omar@example.com", null);
            addKoshari();

            String html = checkoutPage(customer(omar));

            assertThat(html).containsPattern("(?s)<textarea id=\"address\"[^>]*></textarea>")
                    .containsPattern("<input type=\"checkbox\" id=\"saveAddress\" name=\"saveAddress\" value=\"true\" checked=\"checked\">")
                    .containsPattern("<label[^>]*for=\"saveAddress\"[^>]*>Save as my default address</label>");
        }

        @Test
        @DisplayName("A wrong address shows its message under the field, keeps the typed text and the checkbox choice, and places no order")
        void addressErrorUnderField() throws Exception {
            CustomerAccount omar = new AccountFixtures(accounts, hasher).account("omar@example.com", null);
            addKoshari();
            String token = token(checkoutPage(customer(omar)));

            // The box was unticked: a plain form then sends no saveAddress at all.
            String html = mockMvc.perform(post("/checkout").session(session).with(csrf()).with(customer(omar))
                            .param("checkoutToken", token).param("address", "Vill").param("paymentMethod", "CASH"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(between(html, "data-field=\"address\"", "</div>"))
                    .contains(">Vill</textarea>", "aria-invalid=\"true\"",
                            "<p id=\"address-error\" class=\"field__error\" role=\"alert\">" + UserMessages.ADDRESS_INVALID + "</p>");
            assertThat(html).containsPattern("<input type=\"checkbox\" id=\"saveAddress\" name=\"saveAddress\" value=\"true\">");
            assertThat(orders.count()).isZero();
            assertThat(accounts.findById(omar.getId()).orElseThrow().getDefaultAddress()).isNull();
        }

        @Test
        @DisplayName("An older default address of 4 characters is filled in, and \"Place order\" asks for a 5 to 300 character address; no order")
        void shortOldDefaultAddress() throws Exception {
            CustomerAccount old = new AccountFixtures(accounts, hasher).account("old@example.com", "Vill");
            addKoshari();

            String page = checkoutPage(customer(old));
            assertThat(page).containsPattern("(?s)<textarea id=\"address\"[^>]*>Vill</textarea>")
                    .doesNotContain("saveAddress");

            String html = mockMvc.perform(post("/checkout").session(session).with(csrf()).with(customer(old))
                            .param("checkoutToken", token(page)).param("address", "Vill").param("paymentMethod", "CASH"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(html).contains("Enter your delivery address (5 to 300 characters).");
            assertThat(orders.count()).isZero();
        }

        @Test
        @DisplayName("A visitor never sees the checkout page: 303 to the login page that comes back to checkout (C-4, C-6)")
        void visitorNeverSeesThePage() throws Exception {
            addKoshari();

            mockMvc.perform(get("/checkout").session(session))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/login?from=/checkout"));
        }

        @Test
        @DisplayName("The old line \"Have an account? Log in\" is gone from the customer's checkout page")
        void noLoginLine() throws Exception {
            addKoshari();

            assertThat(checkoutPage(asSara())).doesNotContain("Have an account?").doesNotContain("checkout-login");
        }

        @Test
        @DisplayName("After a failed card payment the form shows that order's details, not the account's")
        void paymentFailurePrefillWins() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));
            mockMvc.perform(form(token, OFFICE, "CARD").with(asSara())).andExpect(status().isSeeOther());

            // Back from the payment page without paying: the order is cancelled and its details come back.
            String html = checkoutPage(asSara());

            assertThat(html).contains(UserMessages.PAYMENT_FAILED)
                    .containsPattern("(?s)<textarea id=\"address\"[^>]*>" + OFFICE + "</textarea>");
        }
    }

    @Nested
    @DisplayName("Placing the order as a plain form")
    class PlainForm {

        @Test
        @DisplayName("A cash order placed while logged in is linked to the account")
        void cashLinked() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));

            mockMvc.perform(form(token, "Villa 12, Al Wasl Road, Dubai", "CASH").with(asSara()))
                    .andExpect(status().isSeeOther());

            assertThat(onlyOrder().getCustomerId()).isEqualTo(sara.getId());
        }

        @Test
        @DisplayName("A card order placed while logged in is linked to the account")
        void cardLinked() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));

            mockMvc.perform(form(token, "Villa 12, Al Wasl Road, Dubai", "CARD").with(asSara()))
                    .andExpect(status().isSeeOther());

            assertThat(onlyOrder().getCustomerId()).isEqualTo(sara.getId());
            assertThat(onlyOrder().getStatus()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
        }

        @Test
        @DisplayName("A visitor's order form is refused with 303 to the login page and no order (C-4)")
        void visitorRefused() throws Exception {
            addKoshari();   // this session never logs in

            mockMvc.perform(form("an-old-token", "Villa 12, Al Wasl Road, Dubai", "CASH"))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/login?from=/checkout"));

            assertThat(orders.count()).isZero();
        }

        @Test
        @DisplayName("A name or mobile sent with the form is ignored: the order stores the account's (C-5)")
        void sentNameAndMobileIgnored() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));

            mockMvc.perform(post("/checkout").session(session).with(csrf()).with(asSara())
                            .param("checkoutToken", token).param("name", "Someone Else").param("mobile", "0559999999")
                            .param("address", "Villa 12, Al Wasl Road, Dubai").param("paymentMethod", "CASH"))
                    .andExpect(status().isSeeOther());

            assertThat(onlyOrder().getCustomerName()).isEqualTo("Sara Hassan");
            assertThat(onlyOrder().getMobile()).isEqualTo("+971501234567");
        }

        @Test
        @DisplayName("Without a default address, a ticked box saves the order's address as the default")
        void tickedBoxSaves() throws Exception {
            CustomerAccount omar = new AccountFixtures(accounts, hasher).account("omar@example.com", null);
            addKoshari();
            String token = token(checkoutPage(customer(omar)));

            mockMvc.perform(post("/checkout").session(session).with(csrf()).with(customer(omar))
                            .param("checkoutToken", token).param("address", OFFICE).param("paymentMethod", "CASH")
                            .param("saveAddress", "true"))
                    .andExpect(status().isSeeOther());

            assertThat(accounts.findById(omar.getId()).orElseThrow().getDefaultAddress()).isEqualTo(OFFICE);
            addKoshari();   // the order emptied the cart; the next checkout needs a dish to show its form
            assertThat(checkoutPage(customer(omar))).containsPattern("(?s)<textarea id=\"address\"[^>]*>" + OFFICE + "</textarea>")
                    .doesNotContain("saveAddress");
        }

        @Test
        @DisplayName("Without a default address, an unticked box (nothing sent) saves nothing")
        void untickedBoxSavesNothing() throws Exception {
            CustomerAccount omar = new AccountFixtures(accounts, hasher).account("omar@example.com", null);
            addKoshari();
            String token = token(checkoutPage(customer(omar)));

            mockMvc.perform(post("/checkout").session(session).with(csrf()).with(customer(omar))
                            .param("checkoutToken", token).param("address", OFFICE).param("paymentMethod", "CASH"))
                    .andExpect(status().isSeeOther());

            assertThat(accounts.findById(omar.getId()).orElseThrow().getDefaultAddress()).isNull();
            assertThat(onlyOrder().getAddress()).isEqualTo(OFFICE);
        }

        @Test
        @DisplayName("A changed address is used for this order only: the account keeps its default address")
        void changedAddressForThisOrderOnly() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));

            mockMvc.perform(form(token, OFFICE, "CASH").with(asSara())).andExpect(status().isSeeOther());

            assertThat(onlyOrder().getAddress()).isEqualTo(OFFICE);
            assertThat(accounts.findById(sara.getId()).orElseThrow().getDefaultAddress())
                    .isEqualTo(AccountFixtures.ADDRESS);
        }

        @Test
        @DisplayName("A wrong field gets the checkout message and no order is placed")
        void wrongField() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));

            String html = mockMvc.perform(form(token, "Vill", "CASH").with(asSara()))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(html).contains(UserMessages.ADDRESS_INVALID);
            assertThat(orders.count()).isZero();
        }
    }

    @Nested
    @DisplayName("Placing the order in the background (fetch)")
    class Fetch {

        @Test
        @DisplayName("A cash order sent by fetch while logged in is linked to the account")
        void cashLinked() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));

            mockMvc.perform(fetch(form(token, "Villa 12, Al Wasl Road, Dubai", "CASH").with(asSara())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.ok").value(true));

            assertThat(onlyOrder().getCustomerId()).isEqualTo(sara.getId());
        }

        @Test
        @DisplayName("A card order sent by fetch while logged in is linked to the account")
        void cardLinked() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));

            mockMvc.perform(fetch(form(token, "Villa 12, Al Wasl Road, Dubai", "CARD").with(asSara())))
                    .andExpect(status().isOk());

            assertThat(onlyOrder().getCustomerId()).isEqualTo(sara.getId());
        }

        @Test
        @DisplayName("A visitor's order sent by fetch gets 401 with no body and no order (C-4)")
        void visitorRefused() throws Exception {
            addKoshari();   // this session never logs in

            mockMvc.perform(fetch(form("an-old-token", "Villa 12, Al Wasl Road, Dubai", "CASH")))
                    .andExpect(status().isUnauthorized())
                    .andExpect(content().string(""));

            assertThat(orders.count()).isZero();
        }

        @Test
        @DisplayName("A wrong field sent by fetch gets 422 with the checkout message and no order")
        void wrongField() throws Exception {
            addKoshari();
            String token = token(checkoutPage(asSara()));

            mockMvc.perform(fetch(form(token, "Vill", "CASH").with(asSara())))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.fieldErrors.address").value(UserMessages.ADDRESS_INVALID));

            assertThat(orders.count()).isZero();
        }
    }
}
