package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * The markup rules of the customer pages (USE-1, USE-3, UI-1 to UI-12), checked on every staff page
 * and on admin.js (F5 T073).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff pages follow the same look, phone and keyboard rules as the customer pages (F5, F6 staff reset)")
class StaffPagesMarkupTest {

    private static final Pattern CONTROL = Pattern.compile("<(input|select|textarea)\\b[^>]*>");
    private static final Pattern ID = Pattern.compile("\\bid=\"([^\"]+)\"");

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

    private final Map<String, String> pages = new LinkedHashMap<>();

    @BeforeEach
    void loadPages() throws Exception {
        orders.deleteAll();
        dishes.deleteAll();
        MenuItem koshari = dishes.save(new MenuItem("Koshari", "Fake description", Category.MAINS,
                new BigDecimal("65.00"), 5, true));
        dishes.save(new MenuItem("Fatta", "Fake description", Category.MAINS, new BigDecimal("70.00"), 0, false));
        CustomerOrder order = new CustomerOrder(OrderService.newPublicId(), "Fake Customer", "+971501234567",
                "Fake address, Dubai", PaymentMethod.CASH, OrderStatus.NEW, Instant.parse("2026-12-18T09:30:00Z"));
        order.addLine(koshari.getId(), "Koshari", new BigDecimal("65.00"), 2);
        order = orders.saveAndFlush(order);
        order.assignOrderNumber();
        String n = orders.saveAndFlush(order).getOrderNumber();

        pages.put("login", html(get("/admin/login"), false));
        pages.put("orders", html(get("/admin/orders"), true));
        pages.put("order", html(get("/admin/orders/" + n), true));
        pages.put("cancel", html(get("/admin/orders/" + n + "/cancel?from=list&page=1"), true));
        pages.put("dishes", html(get("/admin/dishes"), true));
        pages.put("dishes with errors", html(post("/admin/dishes/" + koshari.getId()).with(csrf())
                .param("price", "0").param("stock", "x").param("visible", "VISIBLE"), true));

        accounts.deleteAll();
        new AccountFixtures(accounts, hasher).account("sara@example.com");
        pages.put("customer reset", html(get("/admin/customers/reset"), true));
        pages.put("customer reset, not found", html(post("/admin/customers/reset/lookup").with(csrf())
                .param("email", "nobody@example.com"), true));
        pages.put("customer reset question", html(post("/admin/customers/reset/lookup").with(csrf())
                .param("email", "sara@example.com"), true));
        MvcResult reset = mockMvc.perform(post("/admin/customers/reset").with(csrf()).with(user("admin").roles("ADMIN"))
                .param("email", "sara@example.com")).andReturn();
        pages.put("customer reset done", html(get("/admin/customers/reset/done").flashAttrs(reset.getFlashMap()), true));

        pages.put("reports", html(get("/admin/reports?from=2026-12-14&to=2026-12-20"), true));
        pages.put("reports, error", html(get("/admin/reports?from=2026-12-20&to=2026-12-14"), true));
    }

    private String html(MockHttpServletRequestBuilder request, boolean staff) throws Exception {
        if (staff) {
            request.with(user("admin").roles("ADMIN"));
        }
        return mockMvc.perform(request).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Every staff page fits the phone width, is in English and is hidden from search engines")
    void viewportLanguageNoIndex() {
        pages.forEach((name, html) -> assertThat(html).as(name)
                .contains("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">")
                .contains("<html lang=\"en\">")
                .contains("<meta name=\"robots\" content=\"noindex\">")
                .contains("<main id=\"main\""));
    }

    @Test
    @DisplayName("Every visible input and select on a staff page has a label")
    void everyControlHasALabel() {
        pages.forEach((name, html) -> {
            Matcher control = CONTROL.matcher(html);
            while (control.find()) {
                if (control.group().contains("type=\"hidden\"")) {
                    continue;
                }
                Matcher id = ID.matcher(control.group());
                assertThat(id.find()).as("%s: control has an id: %s", name, control.group()).isTrue();
                assertThat(html).as("%s: label for %s", name, id.group(1))
                        .containsPattern("<label[^>]*for=\"" + Pattern.quote(id.group(1)) + "\"");
            }
        });
    }

    @Test
    @DisplayName("Staff pages use only native controls, no inline styles, no onclick and no tab order changes")
    void keyboardAndNoInlineStyles() {
        pages.forEach((name, html) -> assertThat(html).as(name)
                .doesNotContainPattern("tabindex=\"[1-9]")
                .doesNotContain("onclick=")
                .doesNotContain("role=\"button\"")
                .doesNotContain("style=\"")
                .doesNotContainPattern("<a(?![^>]*href=)[^>]*>"));
    }

    @Test
    @DisplayName("Staff pages load admin.js from this site, never the cart script")
    void ownScript() {
        pages.forEach((name, html) -> assertThat(html).as(name)
                .contains("<script src=\"/js/admin.js\" defer></script>")
                .doesNotContain("/js/cart.js"));
    }

    @Test
    @DisplayName("The staff header links to Customer passwords, marked as the current page on the reset pages")
    void customerPasswordsLink() {
        pages.forEach((name, html) -> {
            if (!name.equals("login")) {
                assertThat(html).as(name).contains("href=\"/admin/customers/reset\"", ">Customer passwords</a>");
            }
        });
        assertThat(pages.get("customer reset"))
                .containsPattern("href=\"/admin/customers/reset\"[^>]*aria-current=\"page\"");
        assertThat(pages.get("orders")).doesNotContainPattern("href=\"/admin/customers/reset\"[^>]*aria-current");
    }

    @Test
    @DisplayName("The staff header links to Reports, marked as the current page on the report page (F8)")
    void reportsLink() {
        pages.forEach((name, html) -> {
            if (!name.equals("login")) {
                assertThat(html).as(name).contains("href=\"/admin/reports\"", ">Reports</a>");
            }
        });
        assertThat(pages.get("reports")).containsPattern("href=\"/admin/reports\"[^>]*aria-current=\"page\"");
        assertThat(pages.get("orders")).doesNotContainPattern("href=\"/admin/reports\"[^>]*aria-current");
    }

    @Test
    @DisplayName("Each report table sits in a scroll box named by its heading, and number cells are marked to line up (F8)")
    void reportTables() {
        String html = pages.get("reports");

        for (String title : List.of("daily-title", "top-title", "method-title")) {
            assertThat(html).containsPattern("<div class=\"report-scroll\" role=\"region\" aria-labelledby=\""
                    + title + "\" tabindex=\"0\">");
        }
        assertThat(html).contains("<td class=\"report-num\">", "<label class=\"field__label\" for=\"report-from\">From</label>",
                "<label class=\"field__label\" for=\"report-to\">To</label>", "<form class=\"report-form\" action=\"/admin/reports\" method=\"get\"");
        assertThat(pages.get("reports, error")).doesNotContain("report-scroll");
    }

    @Test
    @DisplayName("The stylesheet styles the report with tokens: scroll boxes, right-aligned even-width numbers, the Total row (F8)")
    void stylesheetHasReportParts() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(css).contains(".report-form", ".report-card", ".report-table tfoot th")
                .containsPattern("\\.report-scroll \\{\\s+overflow-x: auto;")
                .containsPattern("\\.report-table \\.report-num \\{\\s+text-align: right;\\s+font-variant-numeric: tabular-nums;");
    }

    @Test
    @DisplayName("The reset pages are never cached, and the reset question dialog is named by its title")
    void resetPagesNoStoreAndDialog() throws Exception {
        for (String path : List.of("/admin/customers/reset", "/admin/customers/reset/done")) {
            assertThat(mockMvc.perform(get(path).with(user("admin").roles("ADMIN"))).andReturn().getResponse()
                    .getHeader("Cache-Control")).as(path).contains("no-store");
        }
        assertThat(pages.get("customer reset"))
                .containsPattern("<dialog[^>]*aria-labelledby=\"reset-dialog-title\"[^>]*data-reset-dialog")
                .contains("id=\"reset-dialog-title\"", "role=\"status\"", "data-reset-result");
        assertThat(pages.get("customer reset done")).contains("Temporary password for sara@example.com: ");
    }

    @Test
    @DisplayName("admin.js sends forms in the background with the form's CSRF token, and never scrolls or changes the #anchor")
    void scriptStaysInPlace() throws IOException {
        String js = resource("static/js/admin.js");

        assertThat(js).contains("new FormData(form)", "'X-Requested-With': 'fetch'", "event.preventDefault()",
                        "credentials: 'same-origin'", "preventScroll: true")
                .doesNotContain("scrollTo").doesNotContain("scrollIntoView").doesNotContain("location.hash")
                .doesNotContain("innerHTML");
    }

    @Test
    @DisplayName("The stylesheet styles the staff parts with tokens: nav, table rows, cards below 768 px, dialog, dish cards")
    void stylesheetHasStaffParts() throws IOException {
        String css = resource("static/css/site.css");

        assertThat(css).contains("--fb-table-row-h: 56px;", ".staff-nav", ".staff-table", ".staff-notice",
                ".staff-dialog::backdrop", ".dish-admin", "@media (min-width: 768px)", "content: attr(data-label)",
                "@media (prefers-reduced-motion: reduce)");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
