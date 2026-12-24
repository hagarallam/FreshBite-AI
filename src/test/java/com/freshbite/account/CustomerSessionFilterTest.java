package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The HTTP answer when a customer session must end (research.md R4). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("After a password change the old session ends and the next request is handled as a visitor's (F6)")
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

    /** The password hash changes after this login (as when it is changed by hand in the database). */
    private void changePassword() {
        CustomerAccount account = accounts.findById(sara.getId()).orElseThrow();
        ReflectionTestUtils.setField(account, "passwordHash", hasher.hash("Other2026pass"));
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
}
