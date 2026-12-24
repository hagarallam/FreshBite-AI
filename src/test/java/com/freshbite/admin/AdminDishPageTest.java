package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.order.CustomerOrderRepository;

/** The staff dishes page without JavaScript (contracts/admin-routes.md "Dishes", plain path). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff dishes page: every dish with its form, saves as plain forms (F5)")
class AdminDishPageTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private MenuItemRepository dishes;

    private StaffFixtures fx;
    private MenuItem koshari;
    private MenuItem fatta;
    private MenuItem hawawshi;

    @BeforeEach
    void setUp() {
        fx = new StaffFixtures(orders, dishes);
        fx.clear();
        koshari = fx.dish("Koshari", "65.00", 12);
        fatta = fx.dish("Fatta", "70.00", 4, false, Category.MAINS);
        hawawshi = fx.dish("Hawawshi", "40.00", 0, true, Category.SANDWICHES);
    }

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private String dishesPage() throws Exception {
        return mockMvc.perform(get("/admin/dishes").with(staff()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("Every dish is shown by category, hidden Fatta marked Hidden and Hawawshi marked Sold out")
    void page() throws Exception {
        String html = dishesPage();

        assertThat(html).contains(">Mains</h2>").contains(">Sandwiches</h2>")
                .contains(">Koshari</h3>").contains(">Fatta</h3>").contains(">Hawawshi</h3>")
                .containsPattern("data-dish-id=\"" + fatta.getId() + "\"(?s).*?<span class=\"staff-badge\" data-badge-hidden>Hidden</span>")
                .containsPattern("data-dish-id=\"" + hawawshi.getId() + "\"(?s).*?data-badge-sold-out>Sold out</span>");
    }

    @Test
    @DisplayName("Each field has a label, price is a number box from 0.01, stock a text box with a keyboard hint, and On the menu is a select")
    void fields() throws Exception {
        String html = dishesPage();
        long id = koshari.getId();

        assertThat(html)
                .contains("<label class=\"field__label\" for=\"price-" + id + "\">Price (AED)</label>")
                .containsPattern("<input id=\"price-" + id + "\" name=\"price\" type=\"number\" min=\"0.01\" step=\"0.01\" inputmode=\"decimal\"[^>]*value=\"65.00\"")
                .contains("<label class=\"field__label\" for=\"stock-" + id + "\">Stock</label>")
                .containsPattern("<input id=\"stock-" + id + "\" name=\"stock\" type=\"text\" inputmode=\"numeric\"[^>]*value=\"12\"")
                .contains("<label class=\"field__label\" for=\"visible-" + id + "\">On the menu</label>")
                .containsPattern("<select id=\"visible-" + id + "\" name=\"visible\">\\s*<option value=\"VISIBLE\" selected=\"selected\">Visible</option>\\s*<option value=\"HIDDEN\">Hidden</option>");
    }

    @Test
    @DisplayName("A good save goes back to the dishes page with 303")
    void goodSave() throws Exception {
        mockMvc.perform(post("/admin/dishes/" + koshari.getId()).with(staff()).with(csrf())
                        .param("price", "70").param("stock", "20").param("visible", "VISIBLE"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/dishes"));

        MenuItem after = fx.reload(koshari);
        assertThat(after.getPrice()).isEqualByComparingTo("70.00");
        assertThat(after.getStock()).isEqualTo(20);
    }

    @Test
    @DisplayName("Wrong values: 200, the message under each field, aria-invalid, the typed values kept and focus on the first")
    void wrongValues() throws Exception {
        long id = koshari.getId();
        String html = mockMvc.perform(post("/admin/dishes/" + id).with(staff()).with(csrf())
                        .param("price", "5,55").param("stock", "abc").param("visible", "HIDDEN"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html)
                .containsPattern("<input id=\"price-" + id + "\"[^>]*value=\"5,55\"[^>]*aria-invalid=\"true\"[^>]*aria-describedby=\"price-error-" + id + "\"[^>]*autofocus=\"autofocus\">")
                .containsPattern("<p id=\"price-error-" + id + "\" class=\"field__error\" role=\"alert\" data-field-error=\"price\">"
                        + UserMessages.PRICE_INVALID.replace(".", "\\.") + "</p>")
                .containsPattern("<input id=\"stock-" + id + "\"[^>]*value=\"abc\"[^>]*aria-invalid=\"true\"[^>]*aria-describedby=\"stock-error-" + id + "\"[^>]*>")
                .contains(UserMessages.STOCK_INVALID)
                .containsPattern("<option value=\"HIDDEN\" selected=\"selected\">Hidden</option>");
        assertThat(html.split("autofocus=\"autofocus\"", -1)).hasSize(2);
        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo("65.00");
        assertThat(fx.reload(koshari).isActive()).isTrue();
    }

    @Test
    @DisplayName("Extra name and description fields are ignored")
    void extraFieldsIgnored() throws Exception {
        mockMvc.perform(post("/admin/dishes/" + koshari.getId()).with(staff()).with(csrf())
                        .param("price", "65.00").param("stock", "12").param("visible", "VISIBLE")
                        .param("name", "Hacked").param("description", "Hacked"))
                .andExpect(status().isSeeOther());

        MenuItem after = fx.reload(koshari);
        assertThat(after.getName()).isEqualTo("Koshari");
        assertThat(after.getDescription()).isEqualTo("Fake description of Koshari");
    }

    @Test
    @DisplayName("Edited requests: visible=BANANA gives the friendly 400 page; an unknown or non-numeric dish gives 404")
    void editedRequests() throws Exception {
        mockMvc.perform(post("/admin/dishes/" + koshari.getId()).with(staff()).with(csrf())
                        .param("price", "70").param("stock", "1").param("visible", "BANANA"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/admin/dishes/999999").with(staff()).with(csrf())
                        .param("price", "70").param("stock", "1").param("visible", "VISIBLE"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/admin/dishes/abc").with(staff()).with(csrf())
                        .param("price", "70").param("stock", "1").param("visible", "VISIBLE"))
                .andExpect(status().isNotFound());

        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo("65.00");
    }

    @Test
    @DisplayName("A save without the CSRF token is refused with 403 and nothing changes")
    void csrfNeeded() throws Exception {
        mockMvc.perform(post("/admin/dishes/" + koshari.getId()).with(staff())
                        .param("price", "70").param("stock", "1").param("visible", "VISIBLE"))
                .andExpect(status().isForbidden());
        assertThat(fx.reload(koshari).getPrice()).isEqualByComparingTo("65.00");
    }
}
