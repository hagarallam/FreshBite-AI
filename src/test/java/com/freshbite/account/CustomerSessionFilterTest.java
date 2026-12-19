package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The HTTP answer when a customer session must end (research.md R4). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("After a password change elsewhere the old session ends; after a reset the customer must choose a new password first (F6)")
class CustomerSessionFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MutableClock clock;

    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        clock.set(MutableClockConfig.START);
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    /** The password changes after this login (as a staff reset does). */
    private void changePassword() {
        CustomerAccount account = accounts.findById(sara.getId()).orElseThrow();
        account.chooseNewPassword(hasher.hash("Other2026pass"));
        accounts.saveAndFlush(account);
    }

    @Test
    @DisplayName("An unchanged session keeps the customer logged in")
    void unchangedStaysLoggedIn() throws Exception {
        String html = mockMvc.perform(get("/").with(customer(sara)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains("My orders").doesNotContain(">Log in<");
    }

    @Test
    @DisplayName("Menu after a password change: the session is ended and the page is shown as to a visitor")
    void menuShownAsVisitor() throws Exception {
        CustomerPrincipal old = CustomerPrincipal.of(sara);
        changePassword();
        MockHttpSession session = new MockHttpSession();

        String html = mockMvc.perform(get("/").session(session).with(AccountFixtures.customer(old)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains(">Log in<").doesNotContain("My orders");
        assertThat(session.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("Account page after a password change: the session is ended and the visitor goes to the login page")
    void accountPageGoesToLogin() throws Exception {
        CustomerPrincipal old = CustomerPrincipal.of(sara);
        changePassword();

        mockMvc.perform(get("/account/orders").with(AccountFixtures.customer(old)))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    @DisplayName("Account removed: the next request is handled as a visitor")
    void removedAccount() throws Exception {
        CustomerPrincipal old = CustomerPrincipal.of(sara);
        accounts.deleteAll();

        mockMvc.perform(get("/account").with(AccountFixtures.customer(old)))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/login"));
    }

    // ---------- after a staff reset (US7, research.md R4, R5) ----------

    /** Sara after a staff reset, logged in with the temporary password. */
    private CustomerPrincipal resetAndLogIn() {
        CustomerAccount account = accounts.findById(sara.getId()).orElseThrow();
        account.resetPassword(hasher.hash("Tmp7Kd3Np9Qa"), clock.instant().plus(Duration.ofHours(24)));
        return CustomerPrincipal.of(accounts.saveAndFlush(account));
    }

    @Test
    @DisplayName("While a new password is needed, the menu, cart, checkout and My orders go with 303 to Choose a new password")
    void pagesGoToNewPassword() throws Exception {
        CustomerPrincipal principal = resetAndLogIn();

        for (String path : List.of("/", "/cart", "/checkout", "/account", "/account/orders")) {
            mockMvc.perform(get(path).with(AccountFixtures.customer(principal)))
                    .andExpect(status().isSeeOther())
                    .andExpect(header().string("Location", "/account/new-password"));
        }
    }

    @Test
    @DisplayName("While a new password is needed, a background cart add gets 409 with the address to go to, and nothing is added")
    void fetchGets409() throws Exception {
        CustomerPrincipal principal = resetAndLogIn();
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/cart/add").session(session).with(AccountFixtures.customer(principal)).with(csrf())
                        .header("X-Requested-With", "fetch").header("Accept", "application/json").param("dishId", "1"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.redirect").value("/account/new-password"));
        assertThat(session.getAttribute("cart")).isNull();
    }

    @Test
    @DisplayName("While a new password is needed, log out and static files still work")
    void logoutAndStaticAllowed() throws Exception {
        CustomerPrincipal principal = resetAndLogIn();

        mockMvc.perform(get("/css/site.css").with(AccountFixtures.customer(principal))).andExpect(status().isOk());
        mockMvc.perform(get("/account/new-password").with(AccountFixtures.customer(principal)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/logout").with(AccountFixtures.customer(principal)).with(csrf()))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/"));
    }

    @Test
    @DisplayName("A temporary password past 24 hours ends the session: a page goes to the login, a background request gets 401")
    void expiredEndsSession() throws Exception {
        CustomerPrincipal principal = resetAndLogIn();
        clock.advance(Duration.ofHours(24));
        MockHttpSession page = new MockHttpSession();
        MockHttpSession background = new MockHttpSession();

        mockMvc.perform(get("/account/new-password").session(page).with(AccountFixtures.customer(principal)))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/login"));
        mockMvc.perform(post("/cart/add").session(background).with(AccountFixtures.customer(principal)).with(csrf())
                        .header("X-Requested-With", "fetch").param("dishId", "1"))
                .andExpect(status().isUnauthorized());

        assertThat(page.isInvalid()).isTrue();
        assertThat(background.isInvalid()).isTrue();
    }

    @Test
    @DisplayName("A staff reset ends Sara's other session: its next request is shown as to a visitor")
    void resetEndsOtherSession() throws Exception {
        CustomerPrincipal elsewhere = CustomerPrincipal.of(sara);
        resetAndLogIn();
        MockHttpSession session = new MockHttpSession();

        String html = mockMvc.perform(get("/").session(session).with(AccountFixtures.customer(elsewhere)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html).contains(">Log in<").doesNotContain("My orders");
        assertThat(session.isInvalid()).isTrue();
    }
}
