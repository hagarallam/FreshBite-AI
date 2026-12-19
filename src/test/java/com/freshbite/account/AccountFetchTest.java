package com.freshbite.account;

import static com.freshbite.account.AccountFixtures.customer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClockConfig;

/** "My account" saved in the background (F6 US4; research.md R15; contracts/account-routes.md). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("My account saved by fetch: JSON answers, 422 with field messages, nothing saved on error (F6)")
class AccountFetchTest {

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

    private static MockHttpServletRequestBuilder save(String name, String mobile, String address) {
        return post("/account").header("X-Requested-With", "fetch").header("Accept", "application/json")
                .param("name", name).param("mobile", mobile).param("defaultAddress", address);
    }

    @Test
    @DisplayName("Valid details: 200 with \"Your details are saved.\" and the saved values")
    void saved() throws Exception {
        mockMvc.perform(save(" Sara Ali ", "0507654321", "Apartment 804, Dubai Marina").with(customer(sara)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(true))
                .andExpect(jsonPath("$.message").value(UserMessages.DETAILS_SAVED))
                .andExpect(jsonPath("$.name").value("Sara Ali"))
                .andExpect(jsonPath("$.mobile").value("+971507654321"))
                .andExpect(jsonPath("$.defaultAddress").value("Apartment 804, Dubai Marina"))
                .andExpect(jsonPath("$.email").doesNotExist());

        assertThat(accounts.findById(sara.getId()).orElseThrow().getName()).isEqualTo("Sara Ali");
    }

    @Test
    @DisplayName("Wrong details: 422 with each field's message and nothing saved")
    void invalid() throws Exception {
        mockMvc.perform(save("S", "123", "Vila").with(customer(sara)).with(csrf()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.fieldErrors.name").value(UserMessages.NAME_INVALID))
                .andExpect(jsonPath("$.fieldErrors.mobile").value(UserMessages.MOBILE_INVALID))
                .andExpect(jsonPath("$.fieldErrors.defaultAddress").value(UserMessages.ADDRESS_INVALID))
                .andExpect(jsonPath("$.saved").doesNotExist());

        CustomerAccount after = accounts.findById(sara.getId()).orElseThrow();
        assertThat(after.getName()).isEqualTo(AccountFixtures.NAME);
        assertThat(after.getMobile()).isEqualTo(AccountFixtures.MOBILE);
    }

    @Test
    @DisplayName("A removed default address comes back as empty")
    void blankAddress() throws Exception {
        mockMvc.perform(save("Sara Hassan", "0501234567", " ").with(customer(sara)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.defaultAddress").isEmpty());
    }

    @Test
    @DisplayName("A visitor gets 401 and nothing is saved")
    void visitor() throws Exception {
        mockMvc.perform(save("Sara Ali", "0507654321", "Apartment 804, Dubai Marina").with(csrf()))
                .andExpect(status().isUnauthorized());

        assertThat(accounts.findById(sara.getId()).orElseThrow().getName()).isEqualTo(AccountFixtures.NAME);
    }

    @Test
    @DisplayName("Without the CSRF token the save is refused with 403 and nothing is saved")
    void noCsrf() throws Exception {
        mockMvc.perform(save("Sara Ali", "0507654321", "Apartment 804, Dubai Marina").with(customer(sara)))
                .andExpect(status().isForbidden());

        assertThat(accounts.findById(sara.getId()).orElseThrow().getName()).isEqualTo(AccountFixtures.NAME);
    }
}
