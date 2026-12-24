package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Coming back to an order through its private link (F3, R-8)")
class OrderPageTest {

    private static final Instant PLACED = Instant.parse("2026-12-18T10:05:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerOrderRepository orders;

    private CustomerOrder order;

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        order = saveOrder("Mona Ahmed", OrderStatus.NEW);
    }

    @Test
    @DisplayName("The link opens in a new browser with the number, lines, total, payment, status, Dubai time and delivery details")
    void opensInNewSession() throws Exception {
        String html = page("/orders/" + order.getPublicId());

        assertThat(html).contains("Order " + order.getOrderNumber(),
                "2 ×", "Koshari", "65.00 AED", "130.00 AED",
                "1 ×", "Basbousa", "30.00 AED",
                "160.00 AED",
                "Cash on delivery", "Not paid",
                ">Received<",
                "18 Dec 2026, 14:05 Dubai time",
                "Mona Ahmed", "+971501234567", "Villa 12, Al Wasl Road, Dubai");
    }

    @Test
    @DisplayName("The page tells the customer to keep the link private and safe (FR-020)")
    void keepPrivateNote() throws Exception {
        assertThat(page("/orders/" + order.getPublicId())).contains("class=\"notice notice--private\"",
                "Keep this link private and safe: anyone who has it can see your delivery details, and it is the only way back to your order.");
    }

    @Test
    @DisplayName("Search engines are asked not to index the order page")
    void noIndex() throws Exception {
        assertThat(page("/orders/" + order.getPublicId())).contains("<meta name=\"robots\" content=\"noindex\">");
    }

    @Test
    @DisplayName("Every answer sends Referrer-Policy: same-origin, so the private link never leaks to other sites")
    void referrerPolicy() throws Exception {
        mockMvc.perform(get("/orders/" + order.getPublicId()))
                .andExpect(status().isOk())
                .andExpect(header().string("Referrer-Policy", "same-origin"));
        mockMvc.perform(get("/")).andExpect(header().string("Referrer-Policy", "same-origin"));
    }

    @Test
    @DisplayName("A name stored as <b>Mona</b> is shown as text, never as markup")
    void escaped() throws Exception {
        CustomerOrder tricky = saveOrder("<b>Mona</b>", OrderStatus.NEW);

        String html = page("/orders/" + tricky.getPublicId());

        assertThat(html).contains("&lt;b&gt;Mona&lt;/b&gt;").doesNotContain("<b>Mona</b>");
    }

    @Test
    @DisplayName("A plain id, an order number, a changed character, upper case or an unknown link: \"Order not found.\" with 404 and none of the order's data")
    void notFound() throws Exception {
        String id = order.getPublicId();
        char last = id.charAt(id.length() - 1);
        String changed = id.substring(0, id.length() - 1) + (last == '0' ? '1' : '0');
        for (String path : new String[] {"/orders/" + order.getId(), "/orders/12", "/orders/" + order.getOrderNumber(),
                "/orders/" + changed, "/orders/" + id.toUpperCase(Locale.ROOT),
                "/orders/" + OrderService.newPublicId(), "/orders/" + id + "x", "/orders/ " + id}) {
            String body = mockMvc.perform(get(path))
                    .andExpect(status().isNotFound())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(body).as(path).contains("Order not found.")
                    .doesNotContain("Mona", "+971501234567", "Villa 12", "Koshari", "160.00", order.getOrderNumber());
        }
    }

    @Test
    @DisplayName("A malformed, an upper-case and an unknown link get exactly the same 404 page, so a link cannot be guessed piece by piece")
    void sameAnswerForEveryBadLink() throws Exception {
        String malformed = notFoundBody("/orders/12");
        String upperCase = notFoundBody("/orders/" + order.getPublicId().toUpperCase(Locale.ROOT));
        String unknown = notFoundBody("/orders/" + OrderService.newPublicId());

        assertThat(upperCase).isEqualTo(malformed);
        assertThat(unknown).isEqualTo(malformed);
    }

    private String notFoundBody(String path) throws Exception {
        return mockMvc.perform(get(path).session(new MockHttpSession()))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)
                .replaceAll("name=\"_csrf\" value=\"[^\"]*\"", "");
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(OrderStatus.class)
    @DisplayName("Every status shows its customer label, never its code")
    void statusLabels(OrderStatus status) throws Exception {
        CustomerOrder other = saveOrder("Mona Ahmed", status);

        String html = page("/orders/" + other.getPublicId());

        assertThat(html).contains("data-order-status>" + status.customerLabel() + "<");
        for (OrderStatus code : OrderStatus.values()) {
            assertThat(html).doesNotContainPattern("\\b" + code.name() + "\\b");
        }
    }

    @Test
    @DisplayName("The page keeps its parts in the same order: heading and status, lines and total, details, the keep-private note, the way back")
    void sameLayout() throws Exception {
        String html = page("/orders/" + order.getPublicId()).replaceAll("\\s+", " ");

        assertThat(html).containsSubsequence(
                "<section class=\"order-hero\" aria-labelledby=\"order-heading\">",
                "<h1 id=\"order-heading\">Order " + order.getOrderNumber() + "</h1>",
                "Thank you! We have your order.",
                "<p class=\"status-pill status-pill--new\" data-order-status>Received</p>",
                "<div class=\"order-layout\">",
                "<section class=\"summary-card\" aria-labelledby=\"items-title\">",
                "<h2 id=\"items-title\" class=\"summary-card__title\">Your order</h2>",
                "<ul class=\"order-lines\">",
                "<span class=\"order-line__qty\">2 ×</span> <span>Koshari</span>",
                "<p class=\"order-line__unit\"><span>65.00 AED</span> each</p>",
                "<p class=\"order-line__total\">130.00 AED</p>",
                "<span class=\"order-line__qty\">1 ×</span> <span>Basbousa</span>",
                "<p class=\"cart-total\">Total: <strong>160.00 AED</strong></p>",
                "<section class=\"summary-card\" aria-labelledby=\"details-title\">",
                "<h2 id=\"details-title\" class=\"summary-card__title\">Details</h2>",
                "<dl class=\"order-facts\">",
                "<dt>Placed</dt> <dd>18 Dec 2026, 14:05 Dubai time</dd>",
                "<dt>Payment</dt> <dd><span>Cash on delivery</span> · <span>Not paid</span></dd>",
                "<div class=\"order-facts__row order-facts__row--stacked\"> <dt>Deliver to</dt>",
                "<span class=\"order-facts__name\">Mona Ahmed</span> <span>+971501234567</span>",
                "<span class=\"order-facts__address\">Villa 12, Al Wasl Road, Dubai</span>",
                "<p class=\"notice notice--private\">Keep this link private and safe",
                "<p class=\"order-actions\"><a class=\"btn btn--quiet\" href=\"/\">Back to the menu</a></p>");
    }

    private CustomerOrder saveOrder(String name, OrderStatus status) {
        CustomerOrder saved = new CustomerOrder(OrderService.newPublicId(), name, "+971501234567",
                "Villa 12, Al Wasl Road, Dubai", PaymentMethod.CASH, status, PLACED);
        saved.addLine(1L, "Koshari", new BigDecimal("65.00"), 2);
        saved.addLine(2L, "Basbousa", new BigDecimal("30.00"), 1);
        saved = orders.saveAndFlush(saved);
        saved.assignOrderNumber();
        return orders.saveAndFlush(saved);
    }

    private String page(String path) throws Exception {
        return mockMvc.perform(get(path).session(new MockHttpSession()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
