package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;

/** Dish saves sent in the background by admin.js (contracts/admin-routes.md "Dishes", fetch path). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff dish saves by fetch: 200, 422 with field messages, 400 for edited requests (F5)")
class AdminDishFetchTest {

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
        koshari = fx.dish("Koshari", "65.00", 12);
    }

    private MockHttpServletRequestBuilder save(String price, String stock, String visible) {
        return post("/admin/dishes/" + koshari.getId()).header("X-Requested-With", "fetch")
                .param("price", price).param("stock", stock).param("visible", visible);
    }

    @Test
    @DisplayName("A good save answers 200 with the price text, values, visible and sold out")
    void goodSave() throws Exception {
        mockMvc.perform(save("70", "0", "HIDDEN").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.dishId").value(koshari.getId()))
                .andExpect(jsonPath("$.priceText").value("70.00 AED"))
                .andExpect(jsonPath("$.price").value("70.00"))
                .andExpect(jsonPath("$.stock").value(0))
                .andExpect(jsonPath("$.visible").value(false))
                .andExpect(jsonPath("$.soldOut").value(true));
    }

    @Test
    @DisplayName("Wrong values answer 422 with the exact messages per field, and nothing is saved")
    void wrongValues() throws Exception {
        mockMvc.perform(save("abc", "20000", "VISIBLE").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.dishId").value(koshari.getId()))
                .andExpect(jsonPath("$.fieldErrors.price").value(UserMessages.PRICE_INVALID))
                .andExpect(jsonPath("$.fieldErrors.stock").value(UserMessages.STOCK_INVALID));
        mockMvc.perform(save("70", "x", "VISIBLE").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.fieldErrors.price").doesNotExist())
                .andExpect(jsonPath("$.fieldErrors.stock").value(UserMessages.STOCK_INVALID));

        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo("65.00");
        assertThat(fx.stock(koshari)).isEqualTo(12);
    }

    @Test
    @DisplayName("visible=BANANA answers 400 JSON and nothing is saved")
    void badVisible() throws Exception {
        mockMvc.perform(save("70", "1", "BANANA").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ok").value(false));
        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo("65.00");
    }

    @Test
    @DisplayName("Without the CSRF token: 403; a visitor: 401")
    void access() throws Exception {
        mockMvc.perform(save("70", "1", "VISIBLE").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(save("70", "1", "VISIBLE").with(csrf()))
                .andExpect(status().isUnauthorized());
        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo("65.00");
    }
}
