package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Who may open the staff pages (F5 FR-007, FR-030, SC-001; contracts/admin-routes.md "Rules for every staff route"). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Staff pages: only staff get in, everything else stays closed (F5)")
class AdminAccessTest {

    private static final List<String> STAFF_PAGES =
            List.of("/admin", "/admin/orders", "/admin/orders/FB-0001", "/admin/dishes", "/admin/secret");

    private static final List<String> STAFF_POSTS = List.of("/admin/orders/FB-0001/status",
            "/admin/orders/FB-0001/cancel", "/admin/dishes/1");

    @Autowired
    private MockMvc mockMvc;

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private static RequestPostProcessor customer() {
        return user("sara@example.com").roles("CUSTOMER");
    }

    @Test
    @DisplayName("A visitor who opens any staff page is sent to the staff login page")
    void visitorGoesToLogin() throws Exception {
        for (String path : STAFF_PAGES) {
            mockMvc.perform(get(path))
                    .andExpect(status().isFound())
                    .andExpect(redirectedUrl("/admin/login"));
        }
    }

    @Test
    @DisplayName("A visitor's background request to a staff address gets 401 with an empty body, never a page")
    void visitorFetchGets401() throws Exception {
        for (String path : List.of("/admin/orders", "/admin/orders/check?seen=0", "/admin/dishes")) {
            MvcResult result = mockMvc.perform(get(path).header("X-Requested-With", "fetch"))
                    .andExpect(status().isUnauthorized())
                    .andReturn();
            assertThat(result.getResponse().getContentAsString()).as(path).isEmpty();
        }
    }

    @Test
    @DisplayName("A logged-in customer is refused with the friendly 403 page on every staff page and form")
    void customerGets403() throws Exception {
        for (String path : STAFF_PAGES) {
            String body = mockMvc.perform(get(path).with(customer()))
                    .andExpect(status().isForbidden())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            assertThat(body).as(path).doesNotContain("Exception").doesNotContain("at com.");
        }
        for (String path : STAFF_POSTS) {
            mockMvc.perform(post(path).with(customer()).with(csrf()).param("target", "PREPARING"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("Staff who open a staff address that does not exist get the friendly 404 page, with no technical details")
    void staffUnknownAddressIs404() throws Exception {
        String body = mockMvc.perform(get("/admin/secret").with(staff()))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).doesNotContain("Exception").doesNotContain("at com.").doesNotContain("Whitelabel");
    }

    @Test
    @DisplayName("Every staff form sent without its CSRF token is refused with 403 and changes nothing")
    void staffPostsNeedCsrf() throws Exception {
        for (String path : STAFF_POSTS) {
            mockMvc.perform(post(path).with(staff()).param("target", "PREPARING"))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(post("/admin/logout").with(staff())).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Staff pages are never stored by the browser or a proxy (Cache-Control: no-store)")
    void staffPagesAreNotCached() throws Exception {
        mockMvc.perform(get("/admin/orders").with(staff()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
    }

    @Test
    @DisplayName("The public pages still open without logging in, checkout sends a visitor to log in (C-4), and other closed addresses still get 403")
    void publicPagesUnchanged() throws Exception {
        mockMvc.perform(get("/")).andExpect(status().isOk());
        mockMvc.perform(get("/cart")).andExpect(status().isOk());
        mockMvc.perform(get("/checkout")).andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/login?from=/checkout"));
        mockMvc.perform(get("/admin/login")).andExpect(status().isOk());
        mockMvc.perform(get("/secret")).andExpect(status().isForbidden());
    }
}
