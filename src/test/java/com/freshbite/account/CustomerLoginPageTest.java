package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.freshbite.admin.StaffGuardAccess;
import com.freshbite.admin.StaffLoginGuard;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartController;
import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The customer login and logout pages, plain form posts (F6 US2; contracts/account-routes.md). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Customer login and logout pages: one message for every wrong login, the lock, and staff kept apart (F6)")
class CustomerLoginPageTest {

    /** The made-up staff password of the test profile (src/test/resources/application-test.properties). */
    private static final String STAFF_PASSWORD = "test-staff-password-not-real";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private StaffLoginGuard staffGuard;

    @Autowired
    private MutableClock clock;

    private MockHttpSession session;
    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        clock.set(MutableClockConfig.START);
        StaffGuardAccess.reset(staffGuard);
        session = new MockHttpSession();
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    @AfterEach
    void clearStaffLock() {
        StaffGuardAccess.reset(staffGuard);
    }

    private ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/login").session(session).with(csrf())
                .param("email", email).param("password", password));
    }

    private String loginPage() throws Exception {
        return mockMvc.perform(get("/login").session(session))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private Authentication loggedIn() {
        Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        return context instanceof SecurityContext security ? security.getAuthentication() : null;
    }

    @Test
    @DisplayName("The login page has labelled Email and Password fields with the right autocomplete hints and a link to sign up")
    void markup() throws Exception {
        String html = mockMvc.perform(get("/login").param("from", "/cart"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("<h1", ">Log in</h1>")
                .contains("<label class=\"field__label\" for=\"email\">Email</label>",
                        "<label class=\"field__label\" for=\"password\">Password</label>")
                .containsPattern("<input[^>]*id=\"email\"[^>]*type=\"email\"[^>]*autocomplete=\"email\"")
                .containsPattern("<input[^>]*id=\"password\"[^>]*type=\"password\"[^>]*autocomplete=\"current-password\"")
                .containsPattern("<form[^>]*action=\"/login\"[^>]*method=\"post\"")
                .containsPattern("<input type=\"hidden\" name=\"from\" value=\"/cart\">")
                .containsPattern("<button[^>]*type=\"submit\"[^>]*>Log in</button>")
                .contains("New here?")
                .containsPattern("<a[^>]*href=\"/signup\\?from=/cart\"[^>]*>Sign up</a>");
    }

    @Test
    @DisplayName("From checkout the page says \"Log in to place your order.\" and offers \"New here? Create an account\", which keeps the way back to checkout (US4)")
    void fromCheckout() throws Exception {
        String html = mockMvc.perform(get("/login").param("from", "/checkout"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("<p class=\"auth-card__lead\">" + UserMessages.LOGIN_TO_ORDER + "</p>")
                .containsPattern("<input type=\"hidden\" name=\"from\" value=\"/checkout\">")
                .containsPattern("New here\\?\\s*<a[^>]*href=\"/signup\\?from=/checkout\"[^>]*>Create an account</a>");
        // The header keeps its own "Sign up" link; the login card has only "Create an account".
        assertThat(html.substring(html.indexOf("<main"))).doesNotContain(">Sign up</a>");
        assertThat(html.indexOf(UserMessages.LOGIN_TO_ORDER)).as("message above the form")
                .isLessThan(html.indexOf("<form class=\"auth-form\""));
        assertThat(html.replaceAll("<[^>]+>", "").replaceAll("\\s+", " ")).contains("New here? Create an account");
    }

    @Test
    @DisplayName("Without 'from', or from the cart, the page shows neither the checkout message nor \"Create an account\" (US4)")
    void notFromCheckout() throws Exception {
        for (String from : new String[] {null, "/cart"}) {
            var request = get("/login");
            if (from != null) {
                request = request.param("from", from);
            }
            String html = mockMvc.perform(request).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

            assertThat(html).as("from " + from).doesNotContain(UserMessages.LOGIN_TO_ORDER)
                    .doesNotContain("Create an account").doesNotContain("auth-card__lead")
                    .containsPattern("New here\\?\\s*<a[^>]*href=\"/signup\\?from=[^\"]*\"[^>]*>Sign up</a>");
        }
    }

    @Test
    @DisplayName("A 'from' address on another site shows the plain login page, and logging in goes to the menu (US4)")
    void evilFromFallsBackToMenu() throws Exception {
        String html = mockMvc.perform(get("/login").param("from", "https://evil.example"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).doesNotContain("evil.example").doesNotContain(UserMessages.LOGIN_TO_ORDER)
                .contains("<input type=\"hidden\" name=\"from\" value=\"/\">");
        mockMvc.perform(post("/login").session(session).with(csrf())
                        .param("email", "sara@example.com").param("password", AccountFixtures.PASSWORD)
                        .param("from", "https://evil.example"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));
    }

    @Test
    @DisplayName("The right email and password log in and go with 303 to the menu; the session id changes")
    void rightPasswordGoesToMenu() throws Exception {
        String before = session.getId();

        // Like a browser, the login request names its session (the session cookie).
        mockMvc.perform(post("/login").session(session).with(csrf())
                        .with(request -> {
                            request.setRequestedSessionId(before);
                            return request;
                        })
                        .param("email", "sara@example.com").param("password", AccountFixtures.PASSWORD))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));

        assertThat(loggedIn()).isNotNull();
        assertThat(loggedIn().getPrincipal()).isEqualTo(CustomerPrincipal.of(sara));
        assertThat(session.getId()).isNotEqualTo(before);
    }

    @Test
    @DisplayName("Logging in from checkout goes back to checkout")
    void backToCheckout() throws Exception {
        mockMvc.perform(post("/login").session(session).with(csrf())
                        .param("email", "sara@example.com").param("password", AccountFixtures.PASSWORD)
                        .param("from", "/checkout"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/checkout"));
    }

    @Test
    @DisplayName("A 'from' page that is not on the list goes to the menu instead")
    void unsafeFrom() throws Exception {
        mockMvc.perform(post("/login").session(session).with(csrf())
                        .param("email", "sara@example.com").param("password", AccountFixtures.PASSWORD)
                        .param("from", "https://evil.example/"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));
    }

    @Test
    @DisplayName("A visitor sent to log in from My orders lands on My orders after logging in")
    void savedAccountPage() throws Exception {
        mockMvc.perform(get("/account/orders?page=2").session(session))
                .andExpect(redirectedUrl("/login"));

        login("sara@example.com", AccountFixtures.PASSWORD)
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/account/orders?page=2"));
    }

    @Test
    @DisplayName("A wrong password and an unknown email get exactly the same answer: \"Wrong email or password.\"")
    void sameAnswerForWrongPasswordAndUnknownEmail() throws Exception {
        login("sara@example.com", "Wrong2026pass")
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/login"));
        String wrongPassword = loginPage();

        login("nobody@example.com", "Wrong2026pass")
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/login"));
        String unknownEmail = loginPage();

        assertThat(wrongPassword).contains(UserMessages.CUSTOMER_LOGIN_WRONG);
        assertThat(normalise(wrongPassword, "sara@example.com"))
                .isEqualTo(normalise(unknownEmail, "nobody@example.com"));
        assertThat(loggedIn()).isNull();
    }

    private static String normalise(String html, String email) {
        return html.replace(email, "EMAIL").replaceAll("name=\"_csrf\" value=\"[^\"]*\"", "")
                .replaceAll("content=\"[^\"]*\" name=\"_csrf\"", "");
    }

    @Test
    @DisplayName("After a wrong login the typed email is kept, the password is empty, and the message is shown only once")
    void typedEmailKept() throws Exception {
        login(" Sara@Example.com ", "Wrong2026pass");

        String html = loginPage();

        assertThat(html).contains(UserMessages.CUSTOMER_LOGIN_WRONG)
                .containsPattern("<input[^>]*id=\"email\"[^>]*value=\"Sara@Example.com\"")
                .doesNotContain("Wrong2026pass")
                .containsPattern("<p class=\"alert\" role=\"alert\">Wrong email or password.</p>");
        assertThat(html).doesNotContainPattern("<input[^>]*id=\"password\"[^>]*value=");
        assertThat(loginPage()).doesNotContain(UserMessages.CUSTOMER_LOGIN_WRONG);
    }

    @Test
    @DisplayName("The 5th wrong password shows \"Too many attempts. Try again in 15 minutes.\" and the right one is then refused too")
    void lockMessage() throws Exception {
        for (int i = 0; i < 4; i++) {
            login("sara@example.com", "Wrong2026pass");
            assertThat(loginPage()).contains(UserMessages.CUSTOMER_LOGIN_WRONG);
        }
        login("sara@example.com", "Wrong2026pass");
        assertThat(loginPage()).contains(UserMessages.CUSTOMER_LOGIN_LOCKED)
                .doesNotContain(UserMessages.CUSTOMER_LOGIN_WRONG);

        login("sara@example.com", AccountFixtures.PASSWORD).andExpect(header().string("Location", "/login"));
        assertThat(loginPage()).contains(UserMessages.CUSTOMER_LOGIN_LOCKED);
        assertThat(loggedIn()).isNull();
    }

    @Test
    @DisplayName("Log out ends the session, empties the cart and goes with 303 to the menu")
    void logout() throws Exception {
        session.setAttribute(CartController.SESSION_CART, new Cart());
        login("sara@example.com", AccountFixtures.PASSWORD);

        mockMvc.perform(post("/logout").session(session).with(csrf()))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));

        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("Login and logout without the CSRF token are refused with 403")
    void csrfNeeded() throws Exception {
        mockMvc.perform(post("/login").session(session)
                        .param("email", "sara@example.com").param("password", AccountFixtures.PASSWORD))
                .andExpect(status().isForbidden());
        assertThat(loggedIn()).isNull();

        login("sara@example.com", AccountFixtures.PASSWORD);
        mockMvc.perform(post("/logout").session(session)).andExpect(status().isForbidden());
        assertThat(loggedIn()).isNotNull();
    }

    @Test
    @DisplayName("The staff username and password do not work on the customer login: \"Wrong email or password.\"")
    void staffCredentialsRefusedHere() throws Exception {
        login("admin", STAFF_PASSWORD).andExpect(header().string("Location", "/login"));

        assertThat(loginPage()).contains(UserMessages.CUSTOMER_LOGIN_WRONG);
        assertThat(loggedIn()).isNull();
    }

    @Test
    @DisplayName("A customer's email and password do not work on the staff login: \"Wrong username or password.\"")
    void customerCredentialsRefusedOnStaffLogin() throws Exception {
        mockMvc.perform(post("/admin/login").session(session).with(csrf())
                        .param("username", "sara@example.com").param("password", AccountFixtures.PASSWORD))
                .andExpect(status().isSeeOther());

        String html = mockMvc.perform(get("/admin/login").session(session))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(html).contains(UserMessages.STAFF_LOGIN_WRONG);
        assertThat(loggedIn()).isNull();
    }

    @Test
    @DisplayName("5 wrong customer logins do not lock the staff login")
    void customerTriesDoNotLockStaff() throws Exception {
        for (int i = 0; i < 5; i++) {
            login("sara@example.com", "Wrong2026pass");
        }

        assertThat(staffGuard.isLocked()).isFalse();
    }

    @Test
    @DisplayName("5 wrong staff logins do not lock any customer account")
    void staffTriesDoNotLockCustomers() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/admin/login").with(csrf()).param("username", "admin").param("password", "wrong"));
        }
        assertThat(staffGuard.isLocked()).isTrue();

        login("sara@example.com", AccountFixtures.PASSWORD)
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));
        assertThat(accounts.findById(sara.getId()).orElseThrow().getLockedUntil()).isNull();
    }
}
