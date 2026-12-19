package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;

/** Staff logs name the order or dish, never a password, username or customer data (F5 FR-031, PRI-3; research.md R14). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Staff logs: what changed, never passwords, usernames or customer details (F5)")
class AdminLoggingTest {

    private static final String WRONG_PASSWORD = "Fake-Wrong-Password-77";
    private static final String TYPED_USERNAME = "fake-typed-username";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StaffLoginGuard guard;

    @Autowired
    private AdminOrderService orderService;

    @Autowired
    private AdminMenuService menuService;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    private StaffFixtures fx;

    @BeforeEach
    void setUp() {
        guard.reset();
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
    }

    @Test
    @DisplayName("Logins, wrong logins and the lock are logged without the typed username or any password")
    void loginLogs(CapturedOutput output) throws Exception {
        MockHttpSession session = new MockHttpSession();
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/admin/login").session(session).with(csrf())
                    .param("username", TYPED_USERNAME).param("password", WRONG_PASSWORD));
        }
        guard.reset();
        mockMvc.perform(post("/admin/login").session(new MockHttpSession()).with(csrf())
                .param("username", "admin").param("password", AdminLoginTest.PASSWORD));

        assertThat(output.getAll()).contains("Staff login failed")
                .contains("Staff login locked for 15 minutes after 5 wrong logins")
                .contains("Staff login succeeded")
                .doesNotContain(WRONG_PASSWORD).doesNotContain(TYPED_USERNAME)
                .doesNotContain(AdminLoginTest.PASSWORD);
    }

    @Test
    @DisplayName("Status changes and dish edits are logged by order number and dish id, never with customer details")
    void changeLogs(CapturedOutput output) {
        MenuItem koshari = fx.dish("Koshari", "65.00", 5);
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        String n = order.getOrderNumber();

        orderService.advance(n, "PREPARING");
        orderService.cancel(n);
        menuService.update(koshari.getId(), "70.00", "9", "VISIBLE");

        assertThat(output.getAll()).contains("Order " + n + " NEW -> PREPARING by staff")
                .contains("Order " + n + " PREPARING -> CANCELLED by staff")
                .contains("Dish " + koshari.getId() + " updated by staff")
                .doesNotContain(StaffFixtures.NAME).doesNotContain("501234567").doesNotContain(StaffFixtures.ADDRESS);
    }
}
