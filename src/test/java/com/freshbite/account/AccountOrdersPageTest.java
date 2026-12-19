package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static com.freshbite.account.AccountOrderFixtures.PLACED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.common.UserMessages;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;
import com.freshbite.support.MutableClockConfig;

/** The "My orders" page as the browser gets it (F7 US5; contracts/account-routes.md "GET /account/orders"). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("My orders page: rows, pages, the empty state, and only for logged-in customers (F7)")
class AccountOrdersPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerPasswordHasher hasher;

    private AccountOrderFixtures fixtures;
    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        accounts.deleteAll();
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
        fixtures = new AccountOrderFixtures(orders);
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path).with(customer(sara)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Each row shows the number (a link to the order), time, items, total, plain status and payment")
    void rows() throws Exception {
        CustomerOrder order = fixtures.owned(sara, PLACED);
        CustomerOrder failed = fixtures.order(sara.getId(), PaymentMethod.CARD, OrderStatus.CANCELLED, false,
                PLACED.plusSeconds(60), "Koshari", "65.00", 1);

        String html = page("/account/orders");

        assertThat(html).contains("<h1 id=\"orders-title\"", ">My orders</h1>")
                .contains(">Order</th>", ">Placed</th>", ">Items</th>", ">Total</th>", ">Status</th>",
                        ">Payment</th>")
                .contains("href=\"/account/orders/" + order.getOrderNumber() + "\"")
                .contains("18 Dec 2026, 13:30 Dubai time", "3 items", "1 item", "160.00 AED", "Received",
                        "Not paid", "Payment failed")
                .doesNotContain(">NEW<", ">CANCELLED<", "Mona", AccountFixtures.MOBILE);
        assertThat(html.indexOf(failed.getOrderNumber())).isLessThan(html.indexOf(order.getOrderNumber()));
    }

    @Test
    @DisplayName("Page 2 of 3 has links to the previous and next pages; the first page has no Previous")
    void pager() throws Exception {
        for (int i = 0; i < 25; i++) {
            fixtures.owned(sara, PLACED.plusSeconds(i));
        }

        String second = page("/account/orders?page=2");
        String first = page("/account/orders");
        String last = page("/account/orders?page=99");

        assertThat(second).contains("Page 2 of 3")
                .contains("href=\"/account/orders?page=1\"", ">Previous</a>")
                .contains("href=\"/account/orders?page=3\"", ">Next</a>");
        assertThat(first).contains("Page 1 of 3").doesNotContain(">Previous</a>").contains(">Next</a>");
        assertThat(last).contains("Page 3 of 3").contains(">Previous</a>").doesNotContain(">Next</a>");
        assertThat(second).doesNotContainPattern("orders\\?page=[0-9]+#");
    }

    @Test
    @DisplayName("With no orders the page says \"You have no orders yet.\" with a link to the menu")
    void emptyState() throws Exception {
        fixtures.guest(sara, PLACED);

        String html = page("/account/orders");

        assertThat(html).contains(UserMessages.NO_ACCOUNT_ORDERS).contains("You have no orders yet.")
                .contains("href=\"/\"", "Browse the menu")
                .doesNotContain("<table", "Page 1 of 1");
    }

    @Test
    @DisplayName("Text typed into an order, such as <b>, is shown as text and never as markup")
    void escaped() throws Exception {
        fixtures.order(sara.getId(), PaymentMethod.CASH, OrderStatus.NEW, false, PLACED, "<b>Sara</b>",
                AccountFixtures.MOBILE, "<b>Villa</b> 12, Dubai", "<b>Koshari</b>", "65.00", 1);

        assertThat(page("/account/orders")).doesNotContain("<b>");
    }

    @Test
    @DisplayName("A visitor is sent to the login page and lands back on My orders, same page, after logging in")
    void visitorGoesToLoginAndBack() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(get("/account/orders?page=2").session(session))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(post("/login").session(session).with(csrf())
                        .param("email", "sara@example.com").param("password", AccountFixtures.PASSWORD))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/account/orders?page=2"));
    }

    @Test
    @DisplayName("Staff get the friendly 403 page")
    void staffRefused() throws Exception {
        mockMvc.perform(get("/account/orders").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }
}
