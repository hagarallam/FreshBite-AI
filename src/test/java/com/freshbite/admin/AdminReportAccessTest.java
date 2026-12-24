package com.freshbite.admin;

import static com.freshbite.admin.ReportFixtures.dubai;
import static com.freshbite.admin.ReportFixtures.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** Only staff open reports and downloads (F8 US5, FR-001, FR-033; tasks.md T024, T039). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Reports and their downloads are for staff only, and leave no customer data in the logs (F8)")
class AdminReportAccessTest {

    private static final List<String> ROUTES = List.of("/admin/reports", "/admin/reports/daily-sales.csv",
            "/admin/reports/top-dishes.csv");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StaffLoginGuard guard;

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

    @BeforeEach
    void setUp() {
        guard.reset();
        clock.set(Instant.parse("2026-12-20T06:00:00Z"));
        ReportFixtures fx = new ReportFixtures(orders, dishes, accounts, hasher);
        fx.clear();
        MenuItem koshari = fx.dish("Koshari", "65.00");
        fx.cash(OrderStatus.NEW, dubai("2026-12-19T12:00"), line(koshari, 2));
    }

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private static RequestPostProcessor customer() {
        return user("sara@example.com").roles("CUSTOMER");
    }

    @Test
    @DisplayName("A visitor who opens a report or a download is sent to the staff login page")
    void visitorGoesToLogin() throws Exception {
        for (String route : ROUTES) {
            MockHttpServletResponse response = mockMvc.perform(get(route)).andReturn().getResponse();

            assertThat(response.getStatus()).as(route).isEqualTo(302);
            assertThat(response.getRedirectedUrl()).as(route).isEqualTo("/admin/login");
        }
    }

    @Test
    @DisplayName("After logging in from the login page, staff land back on the report they asked for")
    void backToReportAfterLogin() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(get("/admin/reports?from=2026-12-01&to=2026-12-07").session(session));

        MockHttpServletResponse login = mockMvc.perform(post("/admin/login").session(session).with(csrf())
                .param("username", "admin").param("password", AdminLoginTest.PASSWORD)).andReturn().getResponse();

        assertThat(login.getStatus()).isEqualTo(303);
        assertThat(login.getHeader("Location")).isEqualTo("/admin/reports?from=2026-12-01&to=2026-12-07");
    }

    @Test
    @DisplayName("A logged-in customer gets the friendly 403 page and sees no figures")
    void customerGets403() throws Exception {
        for (String route : ROUTES) {
            MockHttpServletResponse response = mockMvc.perform(get(route).with(customer())).andReturn().getResponse();

            assertThat(response.getStatus()).as(route).isEqualTo(403);
            assertThat(response.getContentAsString(StandardCharsets.UTF_8)).as(route)
                    .doesNotContain("130.00", "Koshari", "Daily sales");
        }
    }

    @Test
    @DisplayName("A background request without login gets 401 with an empty body")
    void fetchWithoutLoginGets401() throws Exception {
        for (String route : ROUTES) {
            MockHttpServletResponse response = mockMvc.perform(get(route).header("X-Requested-With", "fetch"))
                    .andReturn().getResponse();

            assertThat(response.getStatus()).as(route).isEqualTo(401);
            assertThat(response.getContentAsString()).as(route).isEmpty();
        }
    }

    @Test
    @DisplayName("Staff open the report and both downloads")
    void staffGetIn() throws Exception {
        for (String route : ROUTES) {
            assertThat(mockMvc.perform(get(route).with(staff())).andReturn().getResponse().getStatus())
                    .as(route).isEqualTo(200);
        }
    }

    @Test
    @DisplayName("A post to a report address changes nothing: 403 without the CSRF token, 405 with it")
    void postIsRefused() throws Exception {
        long before = orders.count();
        for (String route : ROUTES) {
            assertThat(mockMvc.perform(post(route).with(staff())).andReturn().getResponse().getStatus())
                    .as(route).isEqualTo(403);
            assertThat(mockMvc.perform(post(route).with(staff()).with(csrf())).andReturn().getResponse().getStatus())
                    .as(route).isEqualTo(405);
        }
        assertThat(orders.count()).isEqualTo(before);
    }

    @Test
    @DisplayName("After a report and both downloads the log holds no customer name, mobile, address or email")
    void noCustomerDataInLogs(CapturedOutput output) throws Exception {
        for (String route : ROUTES) {
            mockMvc.perform(get(route + "?from=2026-12-14&to=2026-12-20").with(staff()));
        }
        mockMvc.perform(get("/admin/reports?from=bad&to=2026-12-20").with(staff()));

        assertThat(output.getAll()).doesNotContain(ReportFixtures.NAME, ReportFixtures.MOBILE, ReportFixtures.ADDRESS,
                ReportFixtures.EMAIL);
    }
}
