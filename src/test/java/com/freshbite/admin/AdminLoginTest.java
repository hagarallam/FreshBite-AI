package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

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
import org.springframework.test.web.servlet.ResultActions;

import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The staff login page (F5 US1 scenarios 1-9, FR-001 to FR-009; contracts/admin-routes.md "Login page"). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Staff login: the right password gets in, wrong ones get one message, 5 wrong ones lock (F5)")
class AdminLoginTest {

    /** The made-up password of the test profile (src/test/resources/application-test.properties). */
    static final String PASSWORD = "test-staff-password-not-real";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StaffLoginGuard guard;

    @Autowired
    private MutableClock clock;

    private MockHttpSession session;

    @BeforeEach
    void setUp() {
        clock.set(MutableClockConfig.START);
        guard.reset();
        session = new MockHttpSession();
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/admin/login").session(session).with(csrf())
                .param("username", username).param("password", password));
    }

    private String loginPage() throws Exception {
        return mockMvc.perform(get("/admin/login").session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private void expectLoggedIn(boolean loggedIn) throws Exception {
        if (loggedIn) {
            mockMvc.perform(get("/admin/orders").session(session)).andExpect(status().isOk());
        } else {
            mockMvc.perform(get("/admin/orders").session(session)).andExpect(redirectedUrl("/admin/login"));
        }
    }

    @Test
    @DisplayName("admin with the right password lands on the order list")
    void rightPasswordLogsIn() throws Exception {
        login("admin", PASSWORD).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/admin/orders"));
        expectLoggedIn(true);
    }

    @Test
    @DisplayName("The username is matched whatever its letter case: ADMIN also logs in")
    void usernameIgnoresCase() throws Exception {
        login("ADMIN", PASSWORD).andExpect(redirectedUrl("/admin/orders"));
        expectLoggedIn(true);
    }

    @Test
    @DisplayName("After logging in, staff land on the page they first asked for")
    void savedPageAfterLogin() throws Exception {
        mockMvc.perform(get("/admin/dishes").session(session)).andExpect(redirectedUrl("/admin/login"));

        login("admin", PASSWORD).andExpect(redirectedUrlPattern("/admin/dishes*"));
    }

    @Test
    @DisplayName("A refused background request is never the page staff land on after logging in")
    void fetchIsNeverSaved() throws Exception {
        mockMvc.perform(get("/admin/orders/check").param("seen", "0").session(session)
                .header("X-Requested-With", "fetch")).andExpect(status().isUnauthorized());

        login("admin", PASSWORD).andExpect(redirectedUrl("/admin/orders"));
    }

    @Test
    @DisplayName("A wrong password and a wrong username give the same answer: \"Wrong username or password.\"")
    void sameMessageForBoth() throws Exception {
        login("admin", "not-the-password").andExpect(status().isSeeOther()).andExpect(redirectedUrl("/admin/login"));
        String wrongPassword = loginPage();

        session = new MockHttpSession();
        login("nobody", PASSWORD).andExpect(status().isSeeOther()).andExpect(redirectedUrl("/admin/login"));
        String wrongUsername = loginPage();

        assertThat(wrongPassword).contains(UserMessages.STAFF_LOGIN_WRONG);
        assertThat(withoutValues(wrongPassword)).isEqualTo(withoutValues(wrongUsername));
        expectLoggedIn(false);
    }

    @Test
    @DisplayName("After a wrong login the typed username is kept and the password box is empty")
    void usernameKeptPasswordEmpty() throws Exception {
        login("admin", "not-the-password");
        String html = loginPage();

        assertThat(html).containsPattern("<input[^>]*id=\"username\"[^>]*value=\"admin\"")
                .doesNotContain("not-the-password")
                .doesNotContainPattern("<input[^>]*id=\"password\"[^>]*value=\"[^\"]");
    }

    @Test
    @DisplayName("The 5th wrong login in a row already shows \"Too many attempts. Try again in 15 minutes.\"")
    void fifthWrongShowsLock() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("admin", "wrong-" + i);
            assertThat(loginPage()).contains(UserMessages.STAFF_LOGIN_WRONG);
        }
        login("nobody", "wrong-5");
        assertThat(loginPage()).contains(UserMessages.STAFF_LOGIN_LOCKED).doesNotContain(UserMessages.STAFF_LOGIN_WRONG);
    }

    @Test
    @DisplayName("While locked even the right password is refused; after 15 minutes it works again")
    void lockedThenOpen() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("admin", "wrong-" + i);
        }
        login("admin", PASSWORD).andExpect(redirectedUrl("/admin/login"));
        assertThat(loginPage()).contains(UserMessages.STAFF_LOGIN_LOCKED);
        expectLoggedIn(false);

        clock.advance(Duration.ofMinutes(15));
        login("admin", PASSWORD).andExpect(redirectedUrl("/admin/orders"));
        expectLoggedIn(true);
    }

    @Test
    @DisplayName("A password longer than bcrypt can read gets the same wrong-login message, never an error page")
    void veryLongPassword() throws Exception {
        login("admin", "x".repeat(200)).andExpect(redirectedUrl("/admin/login"));
        assertThat(loginPage()).contains(UserMessages.STAFF_LOGIN_WRONG);
    }

    @Test
    @DisplayName("Logging in gives the session a new id (session fixation protection)")
    void newSessionIdAtLogin() throws Exception {
        String before = session.getId();
        // Like a browser, the login request names its session (the session cookie).
        mockMvc.perform(post("/admin/login").session(session).with(csrf())
                .with(request -> {
                    request.setRequestedSessionId(before);
                    return request;
                })
                .param("username", "admin").param("password", PASSWORD))
                .andExpect(redirectedUrl("/admin/orders"));
        assertThat(session.getId()).isNotEqualTo(before);
        expectLoggedIn(true);
    }

    @Test
    @DisplayName("The login form sent without its CSRF token is refused with 403")
    void loginNeedsCsrf() throws Exception {
        mockMvc.perform(post("/admin/login").session(session).param("username", "admin").param("password", PASSWORD))
                .andExpect(status().isForbidden());
        expectLoggedIn(false);
    }

    @Test
    @DisplayName("Log out ends the session, shows \"You are logged out.\" and staff pages need a login again")
    void logout() throws Exception {
        login("admin", PASSWORD);
        mockMvc.perform(post("/admin/logout").session(session).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/login?loggedOut"));

        session = new MockHttpSession();
        String html = mockMvc.perform(get("/admin/login").param("loggedOut", "").session(session))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains("You are logged out.");
        expectLoggedIn(false);
    }

    @Test
    @DisplayName("Log out sent without its CSRF token is refused with 403 and staff stay logged in")
    void logoutNeedsCsrf() throws Exception {
        login("admin", PASSWORD);
        mockMvc.perform(post("/admin/logout").session(session)).andExpect(status().isForbidden());
        expectLoggedIn(true);
    }

    @Test
    @DisplayName("Staff who are already logged in and open the login page go straight to the orders")
    void alreadyLoggedIn() throws Exception {
        login("admin", PASSWORD);
        mockMvc.perform(get("/admin/login").session(session)).andExpect(redirectedUrl("/admin/orders"));
    }

    @Test
    @DisplayName("The login form has labelled Username and Password boxes with the right autocomplete hints, and its message box is an alert")
    void loginMarkup() throws Exception {
        String clean = loginPage();
        assertThat(clean).contains("<label class=\"field__label\" for=\"username\">Username</label>")
                .contains("<label class=\"field__label\" for=\"password\">Password</label>")
                .containsPattern("<input[^>]*id=\"username\"[^>]*autocomplete=\"username\"")
                .containsPattern("<input[^>]*id=\"password\"[^>]*type=\"password\"[^>]*autocomplete=\"current-password\"")
                .contains("Staff login")
                .doesNotContain(UserMessages.STAFF_LOGIN_WRONG);

        login("admin", "wrong");
        assertThat(loginPage()).containsPattern("<p class=\"alert\" role=\"alert\"[^>]*>Wrong username or password.</p>");
    }

    /** The page without attribute values (the typed username and the per-request CSRF token differ). */
    private static String withoutValues(String html) {
        return html.replaceAll("value=\"[^\"]*\"", "value=\"\"");
    }
}
