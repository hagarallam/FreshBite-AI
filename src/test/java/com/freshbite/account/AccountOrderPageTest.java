package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static com.freshbite.account.AccountOrderFixtures.PLACED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;
import com.freshbite.support.MutableClockConfig;

/**
 * Opening one order from "My orders" (F7 US6; plan.md test plan "Own order only"; research.md R11):
 * the ownership check is in the query, and every miss gets the same "Order not found." page.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Account order page: a customer opens only their own orders; anything else is \"Order not found.\" (F7)")
class AccountOrderPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MenuItemRepository dishes;

    private AccountOrderFixtures fixtures;
    private CustomerAccount sara;
    private CustomerAccount omar;
    private CustomerOrder saras;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        accounts.deleteAll();
        AccountFixtures people = new AccountFixtures(accounts, hasher);
        sara = people.account("sara@example.com");
        omar = people.account("omar@example.com");
        fixtures = new AccountOrderFixtures(orders);
        saras = fixtures.order(sara.getId(), PaymentMethod.CASH, OrderStatus.NEW, false, PLACED, "Sara Hassan",
                "+971501234567", "Villa 12, Al Wasl Road, Dubai", "Koshari", "65.00", 2, "Basbousa", "30.00", 1);
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path).with(customer(sara)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String notFound(String path) throws Exception {
        return mockMvc.perform(get(path).with(customer(sara)))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)
                .replaceAll("name=\"_csrf\" value=\"[^\"]*\"", "");
    }

    @Test
    @DisplayName("Her own order shows the lines, copied prices, total, payment, plain status, Dubai time and delivery details")
    void ownOrder() throws Exception {
        String html = page("/account/orders/" + saras.getOrderNumber());

        assertThat(html).contains("<title>Order " + saras.getOrderNumber() + " - FreshBite</title>")
                .contains(">Order " + saras.getOrderNumber() + "</h1>")
                .contains("2 ×", "Koshari", "65.00 AED", "130.00 AED", "1 ×", "Basbousa", "30.00 AED", "160.00 AED")
                .contains("Cash on delivery", "Not paid", ">Received<", "18 Dec 2026, 13:30 Dubai time")
                .contains("Sara Hassan", "+971501234567", "Villa 12, Al Wasl Road, Dubai")
                .contains("href=\"/account/orders\"", "Back to My orders")
                .doesNotContain("Keep this link private", ">NEW<");
    }

    @Test
    @DisplayName("Delivery details are the ones stored on the order, even after she changes her account details")
    void detailsAsStoredOnTheOrder() throws Exception {
        CustomerAccount changed = accounts.findById(sara.getId()).orElseThrow();
        changed.updateDetails("Sara New Name", "+971559876543", "Office 4, Business Bay, Dubai");
        accounts.saveAndFlush(changed);

        assertThat(page("/account/orders/" + saras.getOrderNumber()))
                .contains("Sara Hassan", "+971501234567", "Villa 12, Al Wasl Road, Dubai")
                .doesNotContain("Sara New Name", "+971559876543", "Business Bay");
    }

    @Test
    @DisplayName("An order placed at checkout keeps the mobile it was placed with after she changes her mobile in My account (US5)")
    void placedOrderKeepsOldMobile() throws Exception {
        orders.deleteAll();
        MenuItem koshari = dishes.save(new MenuItem("Koshari", "Fake description of Koshari", Category.MAINS,
                new BigDecimal("65.00"), 30, true));
        MockHttpSession browser = new MockHttpSession();
        mockMvc.perform(post("/cart/add").session(browser).with(csrf()).param("dishId", koshari.getId().toString()))
                .andExpect(status().isSeeOther());
        String checkout = mockMvc.perform(get("/checkout").session(browser).with(customer(sara)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String token = checkout.replaceAll("(?s).*name=\"checkoutToken\" value=\"([^\"]+)\".*", "$1");
        mockMvc.perform(post("/checkout").session(browser).with(csrf()).with(customer(sara))
                        .param("checkoutToken", token).param("address", "Villa 12, Al Wasl Road, Dubai")
                        .param("paymentMethod", "CASH"))
                .andExpect(status().isSeeOther());
        CustomerOrder placed = orders.findAll().getFirst();
        assertThat(placed.getMobile()).isEqualTo("+971501234567");

        mockMvc.perform(post("/account").with(customer(sara)).with(csrf())
                        .param("name", "Sara Hassan").param("mobile", "0559876543")
                        .param("defaultAddress", "Villa 12, Al Wasl Road, Dubai"))
                .andExpect(status().isSeeOther());

        assertThat(accounts.findById(sara.getId()).orElseThrow().getMobile()).isEqualTo("+971559876543");
        assertThat(page("/account/orders/" + placed.getOrderNumber()))
                .contains("+971501234567").doesNotContain("+971559876543");
    }

    @Test
    @DisplayName("Another customer's order, a guest order, unknown and malformed numbers all get the identical \"Order not found.\" 404")
    void everyMissIsTheSame404() throws Exception {
        CustomerOrder omars = fixtures.owned(omar, PLACED);
        CustomerOrder guest = fixtures.guest(sara, PLACED);
        String reference = notFound("/account/orders/" + omars.getOrderNumber());

        assertThat(reference).contains(UserMessages.ORDER_NOT_FOUND)
                .doesNotContain(omars.getOrderNumber(), "Koshari", "160.00", "Villa 12");
        for (String value : new String[] {guest.getOrderNumber(), "FB-999999999", "FB-12", "12",
                saras.getOrderNumber() + "x", "fb-" + saras.getOrderNumber().substring(3), String.valueOf(saras.getId()),
                saras.getPublicId(), "FB-0007x"}) {
            assertThat(notFound("/account/orders/" + value)).as(value).isEqualTo(reference);
        }
    }

    @Test
    @DisplayName("A path that climbs out of the order address (../) is answered 404 before any order is looked up")
    void dotDotNeverShowsAnOrder() throws Exception {
        MockHttpServletResponse answer = mockMvc.perform(get("/account/orders/../" + saras.getOrderNumber())
                        .with(customer(sara)))
                .andReturn().getResponse();
        int code = answer.getStatus();
        String body = answer.getContentAsString(StandardCharsets.UTF_8);

        // Spring Security's firewall refuses paths that are not normalized; for an order address the answer
        // is 404, and the server then shows the same "Order not found." page (RejectedOrderAddressTest).
        assertThat(code).isEqualTo(404);
        assertThat(body).doesNotContain("Koshari", "160.00", "Villa 12");
    }

    @Test
    @DisplayName("The order page of her order (/orders/{id}) still opens for anyone, with no login")
    void privateLinkStillWorks() throws Exception {
        String html = mockMvc.perform(get("/orders/" + saras.getId()).session(new MockHttpSession()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("Order " + saras.getOrderNumber(), "Keep this link private");
    }

    @Test
    @DisplayName("A status change by staff shows on reload as the plain label \"Being prepared\"")
    void statusChangeShows() throws Exception {
        CustomerOrder order = orders.findById(saras.getId()).orElseThrow();
        order.moveTo(OrderStatus.PREPARING);
        orders.saveAndFlush(order);

        assertThat(page("/account/orders/" + saras.getOrderNumber())).contains(">Being prepared<")
                .doesNotContain(">PREPARING<");
    }

    @Test
    @DisplayName("A card order cancelled without payment reads \"Payment failed\" here too")
    void paymentFailedLabel() throws Exception {
        CustomerOrder failed = fixtures.order(sara.getId(), PaymentMethod.CARD, OrderStatus.CANCELLED, false, PLACED,
                "Koshari", "65.00", 1);

        assertThat(page("/account/orders/" + failed.getOrderNumber())).contains(">Payment failed<")
                .contains("Card", "Not paid");
    }

    @Test
    @DisplayName("<b> stored in the name, address or dish name is shown as text, never as markup (FR-038)")
    void escaped() throws Exception {
        CustomerOrder order = fixtures.order(sara.getId(), PaymentMethod.CASH, OrderStatus.NEW, false, PLACED,
                "<b>Sara</b>", "+971501234567", "<b>Villa</b> 12, Dubai", "<b>Koshari</b>", "65.00", 1);

        String html = page("/account/orders/" + order.getOrderNumber());

        assertThat(html).doesNotContain("<b>").contains("&lt;b&gt;Sara&lt;/b&gt;", "&lt;b&gt;Villa&lt;/b&gt; 12");
    }
}
