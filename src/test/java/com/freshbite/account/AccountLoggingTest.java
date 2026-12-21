package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/**
 * Account logs name the account id only: never the email typed, a password,
 * the mobile, the name or an address (F6, PRI-3; plan.md test plan "Logs"; research.md R13).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Account logs hold the account id only, never emails, passwords, mobiles, names or addresses (F6)")
class AccountLoggingTest {

    private static final String EMAIL = "layla.logcheck@example.com";
    private static final String TYPED_EMAIL = "  Layla.LogCheck@Example.com ";
    private static final String NAME = "Layla Fakename";
    private static final String NEW_NAME = "Layla Othername";
    private static final String MOBILE = "0559876543";
    private static final String NEW_MOBILE = "0521112233";
    private static final String ADDRESS = "Villa 77, Fake Street 9, Jumeirah, Dubai";
    private static final String NEW_ADDRESS = "Flat 404, Pretend Tower, Marina, Dubai";
    private static final String PASSWORD = "Logs2026check";
    private static final String WRONG_PASSWORD = "Wrong2026logs";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void setUp() {
        clock.set(MutableClockConfig.START);
        accounts.deleteAll();
    }

    @AfterEach
    void resetClock() {
        clock.set(MutableClockConfig.START);
    }

    private CustomerAccount account() {
        return accounts.findByEmail(EMAIL).orElseThrow();
    }

    private void signUp() throws Exception {
        mockMvc.perform(post("/signup").with(csrf()).session(new MockHttpSession())
                        .param("name", NAME).param("email", TYPED_EMAIL).param("mobile", MOBILE)
                        .param("password", PASSWORD).param("defaultAddress", ADDRESS))
                .andExpect(status().is3xxRedirection());
    }

    private void logIn(String password) throws Exception {
        mockMvc.perform(post("/login").with(csrf()).session(new MockHttpSession())
                        .param("email", TYPED_EMAIL).param("password", password))
                .andExpect(status().is3xxRedirection());
    }

    private void saveDetails() throws Exception {
        mockMvc.perform(post("/account").with(csrf()).with(customer(account()))
                        .param("name", NEW_NAME).param("mobile", NEW_MOBILE).param("defaultAddress", NEW_ADDRESS))
                .andExpect(status().isSeeOther());
    }

    @Test
    @DisplayName("Sign-up, logins (right, wrong, locked) and saved details log the account id and nothing personal")
    void wholeAccountJourney(CapturedOutput output) throws Exception {
        signUp();
        Long id = account().getId();
        logIn(PASSWORD);
        saveDetails();
        for (int i = 0; i < 5; i++) {
            logIn(WRONG_PASSWORD);
        }
        logIn(PASSWORD); // refused: locked

        String prefix = "Customer account " + id;
        assertThat(output.getAll())
                .contains(prefix + " signed up")
                .contains(prefix + ": login ok")
                .contains(prefix + ": details saved")
                .contains(prefix + ": login wrong")
                .contains(prefix + ": locked for 15 minutes after 5 wrong passwords")
                .contains(prefix + ": login refused, account locked");

        String all = output.getAll().toLowerCase();
        assertThat(all).as("no email, in any case or spacing").doesNotContain(EMAIL)
                .doesNotContain("layla.logcheck").doesNotContain("logcheck@");
        assertThat(output.getAll()).as("no password of any kind")
                .doesNotContain(PASSWORD).doesNotContain(WRONG_PASSWORD);
        assertThat(output.getAll()).as("no mobile, in either form")
                .doesNotContain(MOBILE).doesNotContain("559876543")
                .doesNotContain(NEW_MOBILE).doesNotContain("521112233");
        assertThat(output.getAll()).as("no name or address")
                .doesNotContain(NAME).doesNotContain(NEW_NAME).doesNotContain("Fakename").doesNotContain("Othername")
                .doesNotContain("Fake Street").doesNotContain("Pretend Tower");
    }

    @Test
    @DisplayName("A login with an unknown email logs no line with the typed email or password")
    void unknownEmail(CapturedOutput output) throws Exception {
        mockMvc.perform(post("/login").with(csrf()).session(new MockHttpSession())
                        .param("email", "nobody.logcheck@example.com").param("password", WRONG_PASSWORD))
                .andExpect(status().is3xxRedirection());

        assertThat(output.getAll().toLowerCase()).doesNotContain("nobody.logcheck");
        assertThat(output.getAll()).doesNotContain(WRONG_PASSWORD);
    }
}
