package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/** The 30-second new-orders check (F5 FR-012a to FR-012c; research.md R5). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("New-orders check: true only when a cash or paid order was added since the page was built (F5)")
class NewOrdersCheckTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    private StaffFixtures fx;
    private MenuItem koshari;

    @BeforeEach
    void setUp() {
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
        koshari = fx.dish("Koshari", "65.00", 50);
        fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
    }

    private String check(String seen) throws Exception {
        return mockMvc.perform(get("/admin/orders/check").param("seen", seen).with(user("admin").roles("ADMIN"))
                        .header("X-Requested-With", "fetch"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    @DisplayName("Nothing new since the page was built: {\"newOrders\":false}, the only field")
    void nothingNew() throws Exception {
        assertThat(check("1")).isEqualTo("{\"newOrders\":false}");
    }

    @Test
    @DisplayName("A new cash order: true")
    void newCashOrder() throws Exception {
        fx.cash(OrderStatus.NEW, StaffFixtures.T0.plusSeconds(60), koshari, 1);
        assertThat(check("1")).isEqualTo("{\"newOrders\":true}");
    }

    @Test
    @DisplayName("A card order placed earlier and paid now: true")
    void cardOrderPaid() throws Exception {
        CustomerOrder card = fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false,
                StaffFixtures.T0.minusSeconds(600), "A", koshari, 1);
        assertThat(check("1")).isEqualTo("{\"newOrders\":false}");

        CustomerOrder paid = fx.reload(card);
        paid.markPaid();
        paid.moveTo(OrderStatus.NEW);
        orders.saveAndFlush(paid);

        assertThat(check("1")).isEqualTo("{\"newOrders\":true}");
    }

    @Test
    @DisplayName("A card order still waiting for payment: false")
    void awaitingPayment() throws Exception {
        fx.order(PaymentMethod.CARD, OrderStatus.AWAITING_PAYMENT, false, StaffFixtures.T0, "A", koshari, 1);
        assertThat(check("1")).isEqualTo("{\"newOrders\":false}");
    }

    @Test
    @DisplayName("A seen count that is not a number, or is negative, is read as 0")
    void badSeen() throws Exception {
        assertThat(check("abc")).isEqualTo("{\"newOrders\":true}");
        assertThat(check("-3")).isEqualTo("{\"newOrders\":true}");
    }

    @Test
    @DisplayName("A visitor gets 401; a logged-in customer gets 403")
    void access() throws Exception {
        mockMvc.perform(get("/admin/orders/check").param("seen", "0").header("X-Requested-With", "fetch"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/orders/check").param("seen", "0").header("X-Requested-With", "fetch")
                .with(user("mona").roles("CUSTOMER"))).andExpect(status().isForbidden());
    }
}
