package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.freshbite.cart.CartController;
import com.freshbite.menu.Category;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The 30-minute staff idle rule (F5 FR-009, FR-012c, SC-014; research.md R4). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Staff session: ends after 30 minutes without activity; the new-orders check never keeps it open (F5)")
class StaffSessionTimeoutTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MutableClock clock;

    @Autowired
    private StaffLoginGuard guard;

    @Autowired
    private MenuItemRepository dishes;

    private MockHttpSession session;

    @BeforeEach
    void setUp() throws Exception {
        clock.set(MutableClockConfig.START);
        guard.reset();
        session = new MockHttpSession();
        mockMvc.perform(post("/admin/login").session(session).with(csrf())
                .param("username", "admin").param("password", AdminLoginTest.PASSWORD))
                .andExpect(redirectedUrl("/admin/orders"));
        mockMvc.perform(get("/admin/orders").session(session)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("31 minutes without activity: the next staff page goes to the login page and the session is ended")
    void idleSessionEnds() throws Exception {
        clock.advance(Duration.ofMinutes(31));

        mockMvc.perform(get("/admin/orders").session(session)).andExpect(redirectedUrl("/admin/login"));
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("31 minutes without activity: a background request gets 401 instead of a page")
    void idleFetchGets401() throws Exception {
        clock.advance(Duration.ofMinutes(31));

        mockMvc.perform(get("/admin/dishes").session(session).header("X-Requested-With", "fetch"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A staff request at minute 29 keeps the session open until minute 59, and it ends after that")
    void activityKeepsSessionOpen() throws Exception {
        clock.advance(Duration.ofMinutes(29));
        mockMvc.perform(get("/admin/dishes").session(session)).andExpect(status().isOk());

        clock.advance(Duration.ofMinutes(30));
        mockMvc.perform(get("/admin/orders").session(session)).andExpect(status().isOk());

        clock.advance(Duration.ofMinutes(30).plusSeconds(1));
        mockMvc.perform(get("/admin/orders").session(session)).andExpect(redirectedUrl("/admin/login"));
    }

    @Test
    @DisplayName("Checking for new orders every 30 seconds for 31 minutes does not keep an unattended session open")
    void pollingDoesNotCountAsActivity() throws Exception {
        for (int i = 0; i < 62; i++) {
            clock.advance(Duration.ofSeconds(30));
            if (i < 60) {
                mockMvc.perform(get("/admin/orders/check").param("seen", "0").session(session)
                        .header("X-Requested-With", "fetch")).andExpect(status().isOk());
            }
        }
        // 31 minutes after the last real request:
        mockMvc.perform(get("/admin/orders/check").param("seen", "0").session(session)
                .header("X-Requested-With", "fetch")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/admin/orders").session(session)).andExpect(redirectedUrl("/admin/login"));
    }

    @Test
    @DisplayName("A customer's cart session is not touched by the staff idle rule")
    void customerSessionUnaffected() throws Exception {
        dishes.deleteAll();
        MenuItem koshari = dishes.save(new MenuItem("Koshari", "Fake", Category.MAINS, new BigDecimal("65.00"), 30, true));
        MockHttpSession customer = new MockHttpSession();
        mockMvc.perform(post("/cart/add").session(customer).with(csrf()).param("dishId", koshari.getId().toString()))
                .andExpect(status().isSeeOther());

        clock.advance(Duration.ofMinutes(45));
        mockMvc.perform(get("/cart").session(customer)).andExpect(status().isOk());

        assertThat(customer.isInvalid()).isFalse();
        assertThat(customer.getAttribute(CartController.SESSION_CART)).isNotNull();
    }

    // ---- Feature 008 (specs/008 spec.md Edge Cases, T044): the add form sent after the session ended ----

    /** The add-dish form as a browser sends it, with the token the page gave it. */
    private static MockMultipartHttpServletRequestBuilder addDish(String token) {
        MockMultipartHttpServletRequestBuilder request = multipart("/admin/dishes/new");
        request.param("_csrf", token).param("name", "Fake Expired Dish").param("description", "Fake description")
                .param("category", "MAINS").param("portion", "PLATE").param("price", "45").param("stock", "6")
                .param("visible", "on");
        return request;
    }

    private String tokenFromTheForm() throws Exception {
        String form = mockMvc.perform(get("/admin/dishes/new").session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Matcher token = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"").matcher(form);
        assertThat(token.find()).isTrue();
        return token.group(1);
    }

    /** The browser still sends the cookie of a session the server has already thrown away. */
    private static RequestPostProcessor endedSession() {
        return request -> {
            request.setRequestedSessionId("fake-ended-session-id");
            request.setRequestedSessionIdValid(false);
            return request;
        };
    }

    @Test
    @DisplayName("Add dish sent after 31 minutes (session still on the server): the staff login, and no dish is added")
    void addDishAfterIdleGoesToLogin() throws Exception {
        String token = tokenFromTheForm();
        long before = dishes.count();
        clock.advance(Duration.ofMinutes(31));

        mockMvc.perform(addDish(token).session(session)).andExpect(redirectedUrl("/admin/login"));

        assertThat(dishes.count()).isEqualTo(before);
    }

    @Test
    @DisplayName("Add dish sent after the server already ended the session: the staff login (not the 403 page), and no dish is added")
    void addDishAfterSessionEndedGoesToLogin() throws Exception {
        String token = tokenFromTheForm();
        long before = dishes.count();

        mockMvc.perform(addDish(token).with(endedSession())).andExpect(redirectedUrl("/admin/login"));
        mockMvc.perform(multipart("/admin/dishes/1/photo").param("_csrf", token).with(endedSession())
                .header("X-Requested-With", "fetch")).andExpect(status().isUnauthorized());

        assertThat(dishes.count()).isEqualTo(before);
    }

    @Test
    @DisplayName("Add dish without its token in a live staff session is still refused with 403 (SEC-3)")
    void missingTokenInLiveSessionIs403() throws Exception {
        long before = dishes.count();

        mockMvc.perform(addDish("not-the-token").session(session)).andExpect(status().isForbidden());

        assertThat(dishes.count()).isEqualTo(before);
    }
}
