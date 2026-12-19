package com.freshbite.order;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** Checkout for a logged-in customer, and guest checkout unchanged (F6 US3; research.md R9). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Checkout is filled in for a logged-in customer and the order is linked to the account; guests still check out (F6)")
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
                .andExpect(status().isFound());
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

    private CustomerOrder onlyOrder() {
        assertThat(orders.count()).isEqualTo(1);
        return orders.findAll().getFirst();
    }

    @Nested
    @DisplayName("The checkout page")
    class ThePage {

        @Test
        @DisplayName("A logged-in customer finds name, mobile (+971…) and default address filled in, Cash on delivery chosen, and no log-in line")
        void filledFromAccount() throws Exception {
            addKoshari();

            String html = checkoutPage(asSara());

            assertThat(html).containsPattern("<input id=\"name\"[^>]*value=\"Sara Hassan\"")
                    .containsPattern("<input id=\"mobile\"[^>]*value=\"\\+971501234567\"")
                    .containsPattern("(?s)<textarea id=\"address\"[^>]*>Villa 12, Al Wasl Road, Dubai</textarea>")
                    .containsPattern("<input type=\"radio\" name=\"paymentMethod\" value=\"CASH\" checked=\"checked\">")
                    .doesNotContain("Have an account?");
        }

        @Test
        @DisplayName("Without a default address the address field stays empty")
        void noDefaultAddress() throws Exception {
            CustomerAccount omar = new AccountFixtures(accounts, hasher).account("omar@example.com", null);
            addKoshari();

            String html = checkoutPage(customer(omar));

            assertThat(html).containsPattern("<input id=\"name\"[^>]*value=\"Sara Hassan\"")
                    .containsPattern("(?s)<textarea id=\"address\"[^>]*></textarea>");
        }

        @Test
        @DisplayName("A visitor sees \"Have an account? Log in\", linking to the login page and back to checkout")
        void visitorLine() throws Exception {
            addKoshari();

            String html = checkoutPage();

            assertThat(html).containsPattern(
                    "Have an account\\?\\s*<a[^>]*href=\"/login\\?from=/checkout\"[^>]*>Log in</a>");
            assertThat(html.replaceAll("<[^>]+>", "").replaceAll("\\s+", " "))
                    .contains(UserMessages.HAVE_AN_ACCOUNT);
            assertThat(html).containsPattern("<input id=\"name\"[^>]*>").doesNotContain("value=\"Sara Hassan\"");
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
        @DisplayName("A guest order has no account")
        void guestNotLinked() throws Exception {
            addKoshari();
            String token = token(checkoutPage());

            mockMvc.perform(form(token, "Villa 12, Al Wasl Road, Dubai", "CASH")).andExpect(status().isSeeOther());

            assertThat(onlyOrder().getCustomerId()).isNull();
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
        @DisplayName("A guest order sent by fetch has no account")
        void guestNotLinked() throws Exception {
            addKoshari();
            String token = token(checkoutPage());

            mockMvc.perform(fetch(form(token, "Villa 12, Al Wasl Road, Dubai", "CASH"))).andExpect(status().isOk());

            assertThat(onlyOrder().getCustomerId()).isNull();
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
