package com.freshbite.admin;

import static com.freshbite.admin.ReportFixtures.dubai;
import static com.freshbite.admin.ReportFixtures.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The staff report page (F8 US1-US3; specs/005-sales-reports tasks.md T015, T027, T031). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("The sales report page shows the range, the three tables and every F8 message (F8)")
class AdminReportPageTest {

    /** 20 Dec 2026, 10:00 in Dubai. */
    private static final Instant NOW = Instant.parse("2026-12-20T06:00:00Z");
    private static final Pattern DAY_ROW = Pattern.compile("data-report-day");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    private ReportFixtures fx;

    @BeforeEach
    void setUp() {
        clock.set(NOW);
        fx = new ReportFixtures(orders, dishes, accounts, hasher);
        fx.clear();
    }

    private MockHttpServletResponse open(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(user("admin").roles("ADMIN"))).andReturn().getResponse();
    }

    private String page(String query) throws Exception {
        MockHttpServletResponse response = open(get("/admin/reports" + query));
        assertThat(response.getStatus()).as(query).isEqualTo(200);
        return response.getContentAsString(StandardCharsets.UTF_8);
    }

    private static int count(Pattern pattern, String html) {
        Matcher m = pattern.matcher(html);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }

    /** The text of the row marked with {@code marker}, tags removed and spaces collapsed. */
    private static String rowText(String html, String marker) {
        int start = html.indexOf(marker);
        int end = html.indexOf("</tr>", start);
        return html.substring(start, end).replaceAll("<[^>]+>", " ").replaceAll("^[^>]*>", "")
                .replaceAll("\\s+", " ").strip();
    }

    @Test
    @DisplayName("With no dates the page shows the last 7 days: the range line, 7 daily rows and a Total row")
    void defaultReport() throws Exception {
        String html = page("");

        assertThat(html).contains("<h1 id=\"report-title\">Sales reports</h1>", "14 Dec 2026 to 20 Dec 2026",
                "value=\"2026-12-14\"", "value=\"2026-12-20\"", "data-report-total");
        assertThat(count(DAY_ROW, html)).isEqualTo(7);
        assertThat(html).doesNotContain("role=\"alert\"");
    }

    @Test
    @DisplayName("The F8 example: 1-7 Dec shows 42 orders, 5,670.00 AED and 135.00 AED in the Total row")
    void f8ExampleTotals() throws Exception {
        fx.f8Example();

        String html = page("?from=2026-12-01&to=2026-12-07");

        assertThat(rowText(html, "data-report-total")).isEqualTo("Total 42 5,670.00 AED 135.00 AED");
        assertThat(html).doesNotContain("No sales in this period.");
    }

    @Test
    @DisplayName("From after To shows its message under the fields, keeps the typed dates and shows no tables")
    void fromAfterTo() throws Exception {
        String html = page("?from=2026-12-07&to=2026-12-01");

        assertThat(html).contains("The start date must be before the end date.", "value=\"2026-12-07\"",
                "value=\"2026-12-01\"");
        assertThat(html).doesNotContain("report-card", "data-report-total", "Download");
    }

    @Test
    @DisplayName("A range of more than 366 days shows 'Choose a range of up to 366 days.' and no tables")
    void tooLong() throws Exception {
        String html = page("?from=2025-01-01&to=2026-01-02");

        assertThat(html).contains("Choose a range of up to 366 days.", "value=\"2025-01-01\"", "value=\"2026-01-02\"");
        assertThat(html).doesNotContain("report-card");
    }

    @Test
    @DisplayName("A date that can't be read, or only one date, shows 'Enter a valid date.' with the last 7 days, never an error page")
    void invalidDate() throws Exception {
        for (String query : List.of("?from=2026-13-45&to=2026-12-20", "?from=&to=", "?from=abc&to=xyz",
                "?from=2026-12-01", "?to=2026-12-07", "?from=" + "9".repeat(400) + "&to=2026-12-07")) {
            String html = page(query);

            assertThat(html).as(query).contains("Enter a valid date.", "14 Dec 2026 to 20 Dec 2026",
                    "value=\"2026-12-14\"", "value=\"2026-12-20\"");
            assertThat(count(DAY_ROW, html)).as(query).isEqualTo(7);
        }
    }

    @Test
    @DisplayName("With a message, both date fields are marked wrong, point to the message and From gets the focus")
    void messageMarkup() throws Exception {
        String html = page("?from=2026-12-07&to=2026-12-01");

        assertThat(html).containsPattern("<p id=\"report-dates-error\"[^>]*role=\"alert\"")
                .containsPattern("<input id=\"report-from\"[^>]*aria-invalid=\"true\"[^>]*aria-describedby=\"report-dates-error\"[^>]*autofocus")
                .containsPattern("<input id=\"report-to\"[^>]*aria-invalid=\"true\"[^>]*aria-describedby=\"report-dates-error\"");
        assertThat(page("")).doesNotContain("aria-invalid", "autofocus");
    }

    @Test
    @DisplayName("A range with no sales shows 'No sales in this period.' with zeros in the daily table and both payment rows")
    void noSales() throws Exception {
        String html = page("?from=2026-11-01&to=2026-11-03");

        assertThat(html).contains("No sales in this period.");
        assertThat(count(DAY_ROW, html)).isEqualTo(3);
        assertThat(rowText(html, "data-report-total")).isEqualTo("Total 0 0.00 AED 0.00 AED");
        assertThat(html).doesNotContain("data-report-dish");
        assertThat(count(Pattern.compile("data-report-method"), html)).isEqualTo(2);
    }

    @Test
    @DisplayName("The F8 example puts Koshari first in the top 10 with 68 portions, with rank, quantity and AED revenue")
    void topDishes() throws Exception {
        fx.f8Example();

        String html = page("?from=2026-12-01&to=2026-12-07");

        assertThat(html).contains("<h2 id=\"top-title\" class=\"report-card__title\">Top 10 dishes</h2>");
        assertThat(rowText(html, "data-report-dish")).isEqualTo("1 Koshari 68 4,420.00 AED");
        assertThat(count(Pattern.compile("data-report-dish"), html)).isEqualTo(3);
    }

    @Test
    @DisplayName("The cash and card table lists Cash then Card; the F8 example shows 25 and 17 orders")
    void cashAndCard() throws Exception {
        fx.f8Example();

        String html = page("?from=2026-12-01&to=2026-12-07");

        int cash = html.indexOf("data-report-method");
        int card = html.indexOf("data-report-method", cash + 1);
        assertThat(rowText(html.substring(cash), "data-report-method")).startsWith("Cash 25 ");
        assertThat(rowText(html.substring(card), "data-report-method")).startsWith("Card 17 ");
    }

    @Test
    @DisplayName("The page is never cached and shows no customer name, mobile, address or email")
    void noStoreAndNoPersonalData() throws Exception {
        MenuItem koshari = fx.dish("Koshari", "65.00");
        fx.cash(OrderStatus.NEW, dubai("2026-12-19T12:00"), line(koshari, 2));

        MockHttpServletResponse response = open(get("/admin/reports"));
        String html = response.getContentAsString(StandardCharsets.UTF_8);

        assertThat(response.getHeader("Cache-Control")).contains("no-store");
        assertThat(html).contains("Koshari")
                .doesNotContain(ReportFixtures.NAME, ReportFixtures.MOBILE, ReportFixtures.ADDRESS, ReportFixtures.EMAIL);
    }

    @Test
    @DisplayName("The download links carry the range shown")
    void downloadLinks() throws Exception {
        String html = page("?from=2026-12-01&to=2026-12-07");

        assertThat(html).contains("href=\"/admin/reports/daily-sales.csv?from=2026-12-01&amp;to=2026-12-07\"",
                "href=\"/admin/reports/top-dishes.csv?from=2026-12-01&amp;to=2026-12-07\"",
                ">Download daily sales (CSV)</a>", ">Download top dishes (CSV)</a>");
    }
}
