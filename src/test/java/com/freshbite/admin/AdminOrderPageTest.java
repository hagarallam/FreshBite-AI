package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * The staff order pages without JavaScript: the list, the details and the plain-form changes
 * (contracts/admin-routes.md "Order list", "Order details", "Status change", "Cancel").
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff order pages: the list, the details, and status changes as plain forms (F5)")
class AdminOrderPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    private StaffFixtures fx;
    private MenuItem koshari;
    private MenuItem basbousa;

    @BeforeEach
    void setUp() {
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
        koshari = fx.dish("Koshari", "65.00", 5);
        basbousa = fx.dish("Basbousa", "30.00", 5);
    }

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private String page(String url) throws Exception {
        return mockMvc.perform(get(url).with(staff()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    // ---------- list and details (US2) ----------

    @Test
    @DisplayName("A row shows its number as a link, Dubai time, the total, a tel: link, the payment and the status code")
    void rowContent() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.OUT_FOR_DELIVERY, StaffFixtures.T0, koshari, 2, basbousa, 1);
        fx.order(PaymentMethod.CARD, OrderStatus.NEW, true, StaffFixtures.T0.minusSeconds(60), "Omar", koshari, 1);
        String n = order.getOrderNumber();

        String html = page("/admin/orders");

        assertThat(html)
                .containsPattern("<a[^>]* href=\"/admin/orders/" + n + "\">" + n + "</a>")
                .contains("18 Dec 2026, 13:30 Dubai time")
                .contains("160.00 AED")
                .containsPattern("<a href=\"tel:\\+971501234567\">\\+971501234567</a>")
                .contains("Cash on delivery").contains("Not paid")
                .contains("Card").contains(">Paid<")
                .containsPattern("class=\"status-pill staff-pill status-pill--out-for-delivery\"[^>]*>OUT_FOR_DELIVERY<");
    }

    @Test
    @DisplayName("The page carries the listed count for the new-orders check, and shows Page 2 of 3 with Previous and Next")
    void pageData() throws Exception {
        for (int i = 0; i < 45; i++) {
            fx.cash(OrderStatus.NEW, StaffFixtures.T0.plusSeconds(i), koshari, 1);
        }

        String html = page("/admin/orders?page=2");

        assertThat(html).contains("data-seen-count=\"45\"")
                .contains("Page 2 of 3")
                .containsPattern("<a class=\"btn btn--quiet\"\\s+href=\"/admin/orders\\?page=1\">Previous</a>")
                .containsPattern("<a class=\"btn btn--quiet\"\\s+href=\"/admin/orders\\?page=3\">Next</a>");
    }

    @Test
    @DisplayName("No listed orders: \"No orders yet.\"")
    void emptyList() throws Exception {
        fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, StaffFixtures.T0, "A", koshari, 1);

        assertThat(page("/admin/orders")).contains(UserMessages.NO_ORDERS_YET).doesNotContain("<table");
    }

    @Test
    @DisplayName("Customer text is escaped: a name typed as <b>Mona</b> is shown as text")
    void escaping() throws Exception {
        CustomerOrder order = fx.order(PaymentMethod.CASH, OrderStatus.NEW, false, StaffFixtures.T0, "<b>Mona</b>",
                koshari, 1);

        assertThat(page("/admin/orders")).contains("&lt;b&gt;Mona&lt;/b&gt;").doesNotContain("<b>Mona</b>");
        assertThat(page("/admin/orders/" + order.getOrderNumber())).contains("&lt;b&gt;Mona&lt;/b&gt;");
    }

    @Test
    @DisplayName("The details page shows the full address, each line and the total")
    void detailsPage() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2, basbousa, 1);

        String html = page("/admin/orders/" + order.getOrderNumber());

        assertThat(html).contains(StaffFixtures.ADDRESS).contains("Koshari").contains("Basbousa")
                .contains("130.00 AED").contains("160.00 AED").contains("Back to orders");
    }

    @Test
    @DisplayName("An unknown order number, a plain id or a card order waiting for payment: 404 \"Order not found.\"")
    void detailsNotFound() throws Exception {
        CustomerOrder waiting = fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, StaffFixtures.T0,
                "A", koshari, 1);
        for (String path : new String[] {"/admin/orders/FB-9999", "/admin/orders/" + waiting.getId(),
                "/admin/orders/" + waiting.getOrderNumber(), "/admin/orders/FB-12"}) {
            String html = mockMvc.perform(get(path).with(staff()))
                    .andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(html).as(path).contains(UserMessages.ORDER_NOT_FOUND)
                    .doesNotContain("Exception").doesNotContain("at com.").doesNotContain("SQL");
        }
    }

    @Test
    @DisplayName("The new-orders notice is there, hidden, polite and a status region")
    void noticeRegion() throws Exception {
        assertThat(page("/admin/orders"))
                .containsPattern("<div class=\"staff-notice\" role=\"status\" aria-live=\"polite\" hidden data-new-orders");
    }

    // ---------- actions and plain-form changes (US3) ----------

    @Test
    @DisplayName("A NEW row has a Preparing button and a Cancel link to the question page; finished orders have no actions")
    void rowActions() throws Exception {
        CustomerOrder open = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        fx.cash(OrderStatus.DELIVERED, StaffFixtures.T0.minusSeconds(10), koshari, 1);
        fx.cash(OrderStatus.CANCELLED, StaffFixtures.T0.minusSeconds(20), koshari, 1);
        String n = open.getOrderNumber();

        String html = page("/admin/orders");

        assertThat(html)
                .containsPattern("(?s)<form[^>]*action=\"/admin/orders/" + n + "/status\"[^>]*method=\"post\"[^>]*>"
                        + "(?:(?!</form>).)*name=\"_csrf\"(?:(?!</form>).)*name=\"target\" value=\"PREPARING\""
                        + "(?:(?!</form>).)*>Preparing</button>")
                .contains("href=\"/admin/orders/" + n + "/cancel?from=list&amp;page=1\"")
                .contains("data-cancel-question=\"Cancel order " + n + "?\"");
        // Exactly one next-step form and one Cancel link: the finished orders have none.
        assertThat(html.split("data-status-form", -1)).hasSize(2);
        assertThat(html.split("data-cancel-link", -1)).hasSize(2);
    }

    @Test
    @DisplayName("A status change from page 2 goes back to page 2 with 303; from the details page back to the details")
    void statusRedirects() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        String n = order.getOrderNumber();

        MvcResult list = mockMvc.perform(post("/admin/orders/" + n + "/status").with(staff()).with(csrf())
                        .param("target", "PREPARING").param("from", "list").param("page", "2"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/orders?page=2"))
                .andReturn();
        assertThat(list.getResponse().getHeader("Location")).doesNotContain("#");

        mockMvc.perform(post("/admin/orders/" + n + "/status").with(staff()).with(csrf())
                        .param("target", "OUT_FOR_DELIVERY").param("from", "detail"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/orders/" + n));

        mockMvc.perform(post("/admin/orders/" + n + "/status").with(staff()).with(csrf())
                        .param("target", "DELIVERED").param("from", "https://evil.example").param("page", "7"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/orders?page=1"));

        assertThat(fx.status(order)).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    @DisplayName("A refused change goes back with 303 and the next page shows \"This status change is not allowed.\"")
    void refusedShowsAlert() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/admin/orders/" + order.getOrderNumber() + "/status").session(session).with(staff())
                        .with(csrf()).param("target", "DELIVERED").param("from", "list").param("page", "1"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/orders?page=1"));
        // The browser follows the Location header, query string included.
        String html = mockMvc.perform(get("/admin/orders?page=1").session(session).with(staff()))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).containsPattern("<p class=\"alert\" role=\"alert\">" + UserMessages.STATUS_CHANGE_NOT_ALLOWED
                .replace(".", "\\.") + "</p>");
        assertThat(fx.status(order)).isEqualTo(OrderStatus.NEW);
    }

    @Test
    @DisplayName("The cancel question page asks \"Cancel order FB-…?\" with Yes and No, and changes nothing")
    void cancelQuestionPage() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.PREPARING, StaffFixtures.T0, koshari, 2);
        String n = order.getOrderNumber();

        String html = page("/admin/orders/" + n + "/cancel?from=list&page=1");

        assertThat(html).contains(UserMessages.cancelQuestion(n))
                .containsPattern("(?s)<form[^>]*action=\"/admin/orders/" + n + "/cancel\"[^>]*method=\"post\".*?"
                        + "name=\"_csrf\".*?>Yes</button>")
                .containsPattern("<a class=\"btn btn--quiet\" href=\"/admin/orders\\?page=1\">No</a>");
        assertThat(fx.status(order)).isEqualTo(OrderStatus.PREPARING);
        assertThat(fx.stock(koshari)).isEqualTo(5);
    }

    @Test
    @DisplayName("The cancel question for a delivered order goes back with 303 and \"This status change is not allowed.\"")
    void cancelQuestionForDelivered() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.DELIVERED, StaffFixtures.T0, koshari, 2);
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(get("/admin/orders/" + order.getOrderNumber() + "/cancel").param("from", "detail")
                        .session(session).with(staff()))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/orders/" + order.getOrderNumber()));
        String html = mockMvc.perform(get("/admin/orders/" + order.getOrderNumber()).session(session).with(staff()))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains(UserMessages.STATUS_CHANGE_NOT_ALLOWED);
    }

    @Test
    @DisplayName("Yes cancels the order and returns its stock, then goes back with 303")
    void yesCancels() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2);

        mockMvc.perform(post("/admin/orders/" + order.getOrderNumber() + "/cancel").with(staff()).with(csrf())
                        .param("from", "list").param("page", "1"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/orders?page=1"));

        assertThat(fx.status(order)).isEqualTo(OrderStatus.CANCELLED);
        assertThat(fx.stock(koshari)).isEqualTo(7);
    }

    @Test
    @DisplayName("A status change or cancel without the CSRF token is refused with 403 and nothing changes")
    void csrfNeeded() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2);

        mockMvc.perform(post("/admin/orders/" + order.getOrderNumber() + "/status").with(staff())
                .param("target", "PREPARING")).andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/orders/" + order.getOrderNumber() + "/cancel").with(staff()))
                .andExpect(status().isForbidden());

        assertThat(fx.status(order)).isEqualTo(OrderStatus.NEW);
        assertThat(fx.stock(koshari)).isEqualTo(5);
    }

    @Test
    @DisplayName("Changing an order never moves it in the list: it keeps its place by time")
    void changeKeepsPlace() throws Exception {
        CustomerOrder older = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        CustomerOrder newer = fx.cash(OrderStatus.NEW, StaffFixtures.T0.plus(Duration.ofMinutes(5)), koshari, 1);

        mockMvc.perform(post("/admin/orders/" + older.getOrderNumber() + "/status").with(staff()).with(csrf())
                .param("target", "PREPARING").param("from", "list"));

        String html = page("/admin/orders");
        assertThat(html.indexOf(">" + newer.getOrderNumber() + "<"))
                .isLessThan(html.indexOf(">" + older.getOrderNumber() + "<"));
    }
}
