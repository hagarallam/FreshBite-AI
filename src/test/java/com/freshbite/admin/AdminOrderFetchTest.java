package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderStatus;

/** Status changes and cancel sent in the background by admin.js (contracts/admin-routes.md, fetch path). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff order changes by fetch: JSON answers, 409 when refused (F5)")
class AdminOrderFetchTest {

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
        koshari = fx.dish("Koshari", "65.00", 5);
    }

    private ResultActions advance(String number, String target) throws Exception {
        return mockMvc.perform(post("/admin/orders/" + number + "/status").with(user("admin").roles("ADMIN"))
                .with(csrf()).header("X-Requested-With", "fetch").param("target", target));
    }

    private ResultActions cancel(String number) throws Exception {
        return mockMvc.perform(post("/admin/orders/" + number + "/cancel").with(user("admin").roles("ADMIN"))
                .with(csrf()).header("X-Requested-With", "fetch"));
    }

    @Test
    @DisplayName("A step forward answers 200 with the new status, its pill class, the next step and Cancel")
    void advanceJson() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 1);
        String n = order.getOrderNumber();

        advance(n, "PREPARING").andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.orderNumber").value(n))
                .andExpect(jsonPath("$.status").value("PREPARING"))
                .andExpect(jsonPath("$.statusClass").value("preparing"))
                .andExpect(jsonPath("$.next.target").value("OUT_FOR_DELIVERY"))
                .andExpect(jsonPath("$.next.label").value("Out for delivery"))
                .andExpect(jsonPath("$.canCancel").value(true));
        advance(n, "OUT_FOR_DELIVERY").andExpect(status().isOk());
        advance(n, "DELIVERED").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.next").isEmpty())
                .andExpect(jsonPath("$.canCancel").value(false));
    }

    @Test
    @DisplayName("A refused change answers 409 with \"This status change is not allowed.\" and the current status")
    void refusedJson() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.PREPARING, StaffFixtures.T0, koshari, 1);

        advance(order.getOrderNumber(), "PREPARING").andExpect(status().isConflict())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.message").value(UserMessages.STATUS_CHANGE_NOT_ALLOWED))
                .andExpect(jsonPath("$.status").value("PREPARING"))
                .andExpect(jsonPath("$.next.target").value("OUT_FOR_DELIVERY"));
        assertThat(fx.status(order)).isEqualTo(OrderStatus.PREPARING);
    }

    @Test
    @DisplayName("Cancel answers 200 CANCELLED with no more actions; a second cancel answers 409 and adds no stock")
    void cancelJson() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2);

        cancel(order.getOrderNumber()).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.statusClass").value("cancelled"))
                .andExpect(jsonPath("$.next").isEmpty())
                .andExpect(jsonPath("$.canCancel").value(false));
        cancel(order.getOrderNumber()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(UserMessages.STATUS_CHANGE_NOT_ALLOWED));

        assertThat(fx.stock(koshari)).isEqualTo(7);
    }

    @Test
    @DisplayName("Without the CSRF token: 403 and nothing changes")
    void csrfNeeded() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2);

        mockMvc.perform(post("/admin/orders/" + order.getOrderNumber() + "/cancel").with(user("admin").roles("ADMIN"))
                .header("X-Requested-With", "fetch")).andExpect(status().isForbidden());
        assertThat(fx.status(order)).isEqualTo(OrderStatus.NEW);
    }

    @Test
    @DisplayName("A visitor gets 401 with an empty body")
    void visitorGets401() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2);

        String body = mockMvc.perform(post("/admin/orders/" + order.getOrderNumber() + "/status").with(csrf())
                        .header("X-Requested-With", "fetch").param("target", "PREPARING"))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();
        assertThat(body).isEmpty();
        assertThat(fx.status(order)).isEqualTo(OrderStatus.NEW);
    }

    @Test
    @DisplayName("An unknown order answers 404 JSON \"Order not found.\"")
    void unknownOrder() throws Exception {
        advance("FB-9999", "PREPARING").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.message").value(UserMessages.ORDER_NOT_FOUND));
        cancel("not-a-number").andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("The JSON never holds the customer's name, mobile or address, a stack trace or SQL")
    void noPersonalData() throws Exception {
        CustomerOrder order = fx.cash(OrderStatus.NEW, StaffFixtures.T0, koshari, 2);

        String ok = advance(order.getOrderNumber(), "PREPARING").andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        String refused = advance(order.getOrderNumber(), "BANANA").andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        for (String body : new String[] {ok, refused}) {
            assertThat(body).doesNotContain(StaffFixtures.NAME).doesNotContain("501234567")
                    .doesNotContain("Villa").doesNotContain("Exception").doesNotContain("select ");
        }
    }
}
