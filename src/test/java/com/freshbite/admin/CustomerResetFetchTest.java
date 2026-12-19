package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClockConfig;

/** The staff reset in the background from admin.js (F6 US7; contracts/account-routes.md "Staff reset"). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Staff reset with JavaScript: JSON answers for the lookup and the reset, staff only")
class CustomerResetFetchTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    private static MockHttpServletRequestBuilder fetch(String path, String email) {
        return post(path).header("X-Requested-With", "fetch").header("Accept", "application/json")
                .param("email", email);
    }

    private CustomerAccount reload() {
        return accounts.findById(sara.getId()).orElseThrow();
    }

    @Test
    @DisplayName("Lookup of a known email: found, the email and the question")
    void lookupFound() throws Exception {
        mockMvc.perform(fetch("/admin/customers/reset/lookup", "SARA@example.com ").with(user("admin").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.found").value(true))
                .andExpect(jsonPath("$.email").value("sara@example.com"))
                .andExpect(jsonPath("$.question").value("Reset the password for sara@example.com?"));
        assertThat(reload().isMustChooseNewPassword()).isFalse();
    }

    @Test
    @DisplayName("Lookup of an unknown email: not found with \"No customer account has this email.\"")
    void lookupNotFound() throws Exception {
        mockMvc.perform(fetch("/admin/customers/reset/lookup", "nobody@example.com").with(user("admin").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.found").value(false))
                .andExpect(jsonPath("$.message").value(UserMessages.NO_CUSTOMER_ACCOUNT));
    }

    @Test
    @DisplayName("Reset: reset true and the one-time text with the temporary password, which logs in")
    void reset() throws Exception {
        String json = mockMvc.perform(fetch("/admin/customers/reset", "sara@example.com")
                        .with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.reset").value(true))
                .andExpect(jsonPath("$.message", Matchers.matchesPattern("Temporary password for sara@example\\.com: "
                        + "[A-Za-z2-9]{12}\\. Read it to the customer now\\. It is shown only once and works for 24 hours\\.")))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        String password = json.replaceAll("(?s).*sara@example\\.com: ([A-Za-z2-9]{12})\\..*", "$1");
        assertThat(hasher.matches(password, reload().getPasswordHash())).isTrue();
        assertThat(json).doesNotContain("$2a$", "passwordHash", AccountFixtures.MOBILE, "Villa");
    }

    @Test
    @DisplayName("Reset of an unknown email: 404 with found false and the message; nothing changes")
    void resetUnknown() throws Exception {
        mockMvc.perform(fetch("/admin/customers/reset", "nobody@example.com").with(user("admin").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.found").value(false))
                .andExpect(jsonPath("$.message").value(UserMessages.NO_CUSTOMER_ACCOUNT));
        assertThat(reload().isMustChooseNewPassword()).isFalse();
    }

    @Test
    @DisplayName("A visitor gets 401, a customer 403, and a request without the CSRF token 403; nothing changes")
    void refused() throws Exception {
        mockMvc.perform(fetch("/admin/customers/reset", "sara@example.com").with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(fetch("/admin/customers/reset", "sara@example.com").with(AccountFixtures.customer(sara))
                        .with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(fetch("/admin/customers/reset", "sara@example.com").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(fetch("/admin/customers/reset/lookup", "sara@example.com").with(csrf()))
                .andExpect(status().isUnauthorized());

        assertThat(reload().isMustChooseNewPassword()).isFalse();
    }
}
