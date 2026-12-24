package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.cart.CartController;

/** The staff header and page shell (research.md R13, UI-4, UI-10). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff pages have their own header: Orders, Dishes, Log out and no cart (F5)")
class StaffLayoutTest {

    @Autowired
    private MockMvc mockMvc;

    private String staffPage(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/admin/orders").session(session).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("The staff header shows 'FreshBite staff', links to Orders and Dishes, and a Log out button that posts with its CSRF token")
    void staffHeader() throws Exception {
        String html = staffPage(new MockHttpSession());

        assertThat(html).contains("FreshBite staff")
                .containsPattern("<a[^>]*href=\"/admin/orders\"[^>]*>Orders</a>")
                .containsPattern("<a[^>]*href=\"/admin/dishes\"[^>]*>Dishes</a>")
                .containsPattern("(?s)<form[^>]*action=\"/admin/logout\"[^>]*method=\"post\"[^>]*>.*?name=\"_csrf\".*?Log out")
                .containsPattern("<a[^>]*aria-current=\"page\"[^>]*>Orders</a>");
    }

    @Test
    @DisplayName("Staff pages have no cart button, are hidden from search engines and load admin.js from this site")
    void noCartNoIndexOwnScript() throws Exception {
        String html = staffPage(new MockHttpSession());

        assertThat(html).doesNotContain("data-cart-button")
                .contains("<meta name=\"robots\" content=\"noindex\">")
                .containsPattern("<script src=\"/js/admin.js\" defer></script>");
    }

    @Test
    @DisplayName("Opening a staff page never reads or creates a cart (research.md R13)")
    void noCartOnStaffPages() throws Exception {
        MockHttpSession session = new MockHttpSession();
        staffPage(session);

        assertThat(session.getAttribute(CartController.SESSION_CART)).isNull();
    }

    @Test
    @DisplayName("The customer pages keep their own header with the cart button and without the staff links")
    void customerHeaderUnchanged() throws Exception {
        String html = mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("data-cart-button").doesNotContain("FreshBite staff")
                .doesNotContain("/admin/logout");
    }
}
