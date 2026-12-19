package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.servlet.FlashMap;

import com.freshbite.account.AccountFixtures;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClockConfig;

/** The staff reset pages without JavaScript (F6 US7; contracts/account-routes.md "Staff reset"). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Staff reset pages without JavaScript: find, ask, reset once, show the temporary password once")
class CustomerResetPageTest {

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

    private static RequestPostProcessor staff() {
        return user("admin").roles("ADMIN");
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.with(staff()))
                .andExpect(header().string("Cache-Control", Matchers.containsString("no-store")));
    }

    private static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private CustomerAccount reload() {
        return accounts.findById(sara.getId()).orElseThrow();
    }

    @Test
    @DisplayName("The form has a labelled email field and a Find account button")
    void form() throws Exception {
        String html = body(perform(get("/admin/customers/reset")).andExpect(status().isOk()).andReturn());

        assertThat(html).contains(">Reset customer password</h1>")
                .containsPattern("<label[^>]*for=\"reset-email\"[^>]*>Customer email</label>")
                .contains("id=\"reset-email\"", "name=\"email\"", "type=\"email\"", ">Find account</button>")
                .contains("action=\"/admin/customers/reset/lookup\"", "name=\"_csrf\"");
    }

    @Test
    @DisplayName("A known email gets the question \"Reset the password for sara@example.com?\" with Yes and No")
    void lookupFound() throws Exception {
        String html = body(perform(post("/admin/customers/reset/lookup").with(csrf()).param("email", " Sara@Example.com "))
                .andExpect(status().isOk()).andReturn());

        assertThat(html).contains(UserMessages.resetQuestion("sara@example.com"))
                .contains("Reset the password for sara@example.com?")
                .contains("action=\"/admin/customers/reset\"", "name=\"email\" value=\"sara@example.com\"",
                        ">Yes</button>", "href=\"/admin/customers/reset\"", ">No</a>");
        assertThat(reload().isMustChooseNewPassword()).isFalse();
    }

    @Test
    @DisplayName("An unknown email gets \"No customer account has this email.\" under the field, typed value kept")
    void lookupNotFound() throws Exception {
        String html = body(perform(post("/admin/customers/reset/lookup").with(csrf()).param("email", "nobody@example.com"))
                .andExpect(status().isOk()).andReturn());

        assertThat(html).contains(UserMessages.NO_CUSTOMER_ACCOUNT).contains("No customer account has this email.")
                .contains("value=\"nobody@example.com\"", "aria-invalid=\"true\"", "autofocus=\"autofocus\"")
                .doesNotContain("Reset the password for");
    }

    @Test
    @DisplayName("Yes resets and goes with 303 to the done page, which shows the temporary password once")
    void resetShowsPasswordOnce() throws Exception {
        MvcResult reset = perform(post("/admin/customers/reset").with(csrf()).param("email", "sara@example.com"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/customers/reset/done"))
                .andReturn();
        FlashMap flash = reset.getFlashMap();
        assertThat(reload().isMustChooseNewPassword()).isTrue();

        String done = body(perform(get("/admin/customers/reset/done").flashAttrs(flash))
                .andExpect(status().isOk()).andReturn());

        assertThat(done).containsPattern("Temporary password for sara@example\\.com: [A-Za-z2-9]{12}\\. Read it to the"
                + " customer now\\. It is shown only once and works for 24 hours\\.");
        String password = done.replaceAll("(?s).*Temporary password for sara@example\\.com: ([A-Za-z2-9]{12})\\..*", "$1");
        assertThat(hasher.matches(password, reload().getPasswordHash())).isTrue();
        assertThat(reset.getResponse().getContentAsString()).doesNotContain(password);
        assertThat(reset.getResponse().getHeader("Location")).doesNotContain(password);
    }

    @Test
    @DisplayName("Opening the done page again shows the form, no password, and resets nothing")
    void reloadDoneShowsForm() throws Exception {
        perform(post("/admin/customers/reset").with(csrf()).param("email", "sara@example.com"));
        String hash = reload().getPasswordHash();

        perform(get("/admin/customers/reset/done"))
                .andExpect(status().isSeeOther())
                .andExpect(header().string("Location", "/admin/customers/reset"));
        assertThat(reload().getPasswordHash()).isEqualTo(hash);
    }

    @Test
    @DisplayName("No goes back to the form and changes nothing")
    void noChangesNothing() throws Exception {
        String hash = sara.getPasswordHash();

        perform(get("/admin/customers/reset")).andExpect(status().isOk());

        assertThat(reload().getPasswordHash()).isEqualTo(hash);
        assertThat(reload().isMustChooseNewPassword()).isFalse();
    }

    @Test
    @DisplayName("Resetting an unknown email shows the form with \"No customer account has this email.\"")
    void resetUnknown() throws Exception {
        String html = body(perform(post("/admin/customers/reset").with(csrf()).param("email", "nobody@example.com"))
                .andExpect(status().isOk()).andReturn());

        assertThat(html).contains(UserMessages.NO_CUSTOMER_ACCOUNT).doesNotContain("Temporary password");
    }

    @Test
    @DisplayName("Without the CSRF token the reset is refused with 403 and nothing changes")
    void csrfNeeded() throws Exception {
        mockMvc.perform(post("/admin/customers/reset").with(staff()).param("email", "sara@example.com"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/admin/customers/reset/lookup").with(staff()).param("email", "sara@example.com"))
                .andExpect(status().isForbidden());

        assertThat(reload().isMustChooseNewPassword()).isFalse();
    }

    @Test
    @DisplayName("A visitor is sent to the staff login; a customer gets 403")
    void onlyStaff() throws Exception {
        mockMvc.perform(get("/admin/customers/reset")).andExpect(status().isFound())
                .andExpect(header().string("Location", Matchers.endsWith("/admin/login")));
        mockMvc.perform(get("/admin/customers/reset").with(AccountFixtures.customer(sara)))
                .andExpect(status().isForbidden());
    }
}
