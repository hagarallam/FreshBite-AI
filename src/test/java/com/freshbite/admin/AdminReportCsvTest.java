package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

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

import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The two CSV downloads (F8 US4; specs/005-sales-reports tasks.md T035). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("The CSV downloads match the page, hold no personal data, and refuse a bad range (F8)")
class AdminReportCsvTest {

    private static final Instant NOW = Instant.parse("2026-12-20T06:00:00Z");
    private static final List<String> ROUTES = List.of("/admin/reports/daily-sales.csv", "/admin/reports/top-dishes.csv");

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

    private MockHttpServletResponse download(String url) throws Exception {
        return mockMvc.perform(get(url).with(user("admin").roles("ADMIN"))).andReturn().getResponse();
    }

    @Test
    @DisplayName("Both files come as UTF-8 CSV attachments with their file names, never cached")
    void headers() throws Exception {
        MockHttpServletResponse daily = download(ROUTES.get(0) + "?from=2026-12-01&to=2026-12-07");
        MockHttpServletResponse top = download(ROUTES.get(1) + "?from=2026-12-01&to=2026-12-07");

        for (MockHttpServletResponse response : List.of(daily, top)) {
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentType()).isEqualTo("text/csv;charset=UTF-8");
            assertThat(response.getHeader("Cache-Control")).contains("no-store");
        }
        assertThat(daily.getHeader("Content-Disposition"))
                .isEqualTo("attachment; filename=\"freshbite-daily-sales-2026-12-01-to-2026-12-07.csv\"");
        assertThat(top.getHeader("Content-Disposition"))
                .isEqualTo("attachment; filename=\"freshbite-top-dishes-2026-12-01-to-2026-12-07.csv\"");
    }

    @Test
    @DisplayName("For the F8 example the files hold the page's figures: 7 days of 6 orders and Koshari first with 68")
    void f8ExampleFigures() throws Exception {
        fx.f8Example();

        String daily = download(ROUTES.get(0) + "?from=2026-12-01&to=2026-12-07").getContentAsString(StandardCharsets.UTF_8);
        String top = download(ROUTES.get(1) + "?from=2026-12-01&to=2026-12-07").getContentAsString(StandardCharsets.UTF_8);

        assertThat(daily.split("\r\n")).hasSize(8);
        assertThat(daily).contains("2026-12-01,6,").contains("2026-12-07,6,").doesNotContain("Total");
        assertThat(top.split("\r\n")[1]).isEqualTo("1,Koshari,68,4420.00");
        assertThat(top.split("\r\n")).hasSize(4);
    }

    @Test
    @DisplayName("With no dates the files cover the last 7 days")
    void defaultRange() throws Exception {
        MockHttpServletResponse daily = download(ROUTES.get(0));

        assertThat(daily.getHeader("Content-Disposition")).contains("freshbite-daily-sales-2026-12-14-to-2026-12-20.csv");
        assertThat(daily.getContentAsString(StandardCharsets.UTF_8).split("\r\n")).hasSize(8);
    }

    @Test
    @DisplayName("A bad range gives no file but a 303 back to the report page with the same dates, where the message shows")
    void badRangeGoesBackToPage() throws Exception {
        String[][] cases = {
            {"?from=2026-12-07&to=2026-12-01", "/admin/reports?from=2026-12-07&to=2026-12-01",
                "The start date must be before the end date."},
            {"?from=2025-01-01&to=2026-01-02", "/admin/reports?from=2025-01-01&to=2026-01-02",
                "Choose a range of up to 366 days."},
            {"?from=2026-13-45&to=2026-12-20", "/admin/reports?from=2026-13-45&to=2026-12-20", "Enter a valid date."},
            {"?from=2026-12-01", "/admin/reports?from=2026-12-01", "Enter a valid date."}};
        for (String route : ROUTES) {
            for (String[] c : cases) {
                MockHttpServletResponse response = download(route + c[0]);

                assertThat(response.getStatus()).as(route + c[0]).isEqualTo(303);
                assertThat(response.getHeader("Location")).as(route + c[0]).isEqualTo(c[1]).doesNotContain("#");
                assertThat(response.getContentAsByteArray()).isEmpty();
                assertThat(response.getHeader("Content-Disposition")).isNull();

                String page = mockMvc.perform(get(c[1]).with(user("admin").roles("ADMIN"))).andReturn()
                        .getResponse().getContentAsString(StandardCharsets.UTF_8);
                assertThat(page).as(c[1]).contains(c[2]);
            }
        }
    }

    @Test
    @DisplayName("Odd characters in a refused date are encoded in the way back, so they can't add parameters or an #anchor")
    void oddCharactersEncoded() throws Exception {
        for (String route : ROUTES) {
            MockHttpServletResponse response = mockMvc.perform(get(route).param("from", "a&b#c=d")
                    .param("to", "x y+z").with(user("admin").roles("ADMIN"))).andReturn().getResponse();

            assertThat(response.getStatus()).isEqualTo(303);
            assertThat(response.getHeader("Location")).isEqualTo("/admin/reports?from=a%26b%23c%3Dd&to=x%20y%2Bz");
        }
    }

    @Test
    @DisplayName("Neither file holds a customer name, mobile, address, email or order number")
    void noPersonalData() throws Exception {
        ReportFixtures.Example example = fx.f8Example();

        for (String route : ROUTES) {
            String csv = download(route + "?from=2026-12-01&to=2026-12-07").getContentAsString(StandardCharsets.UTF_8);

            assertThat(csv).as(route).doesNotContain(ReportFixtures.NAME, ReportFixtures.MOBILE,
                    ReportFixtures.ADDRESS, ReportFixtures.EMAIL, "FB-");
            for (CustomerOrder order : example.counted()) {
                assertThat(csv).doesNotContain(order.getPublicId());
            }
        }
    }
}
