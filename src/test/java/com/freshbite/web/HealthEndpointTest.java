package com.freshbite.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The host's health check (docs/DEPLOY-RAILWAY.md): only {@code GET /actuator/health} is open, it
 * says only UP or DOWN, and every other actuator address stays denied (F5 deny by default, SEC-7).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Health check for the host: open, short, and the only actuator address")
class HealthEndpointTest {

    private static final List<String> HIDDEN = List.of("/actuator", "/actuator/env", "/actuator/beans",
            "/actuator/info", "/actuator/configprops", "/actuator/mappings", "/actuator/health/db");

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("A visitor who is not logged in gets 200 and status UP from /actuator/health")
    void healthIsOpenAndUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @DisplayName("The health answer shows no details: no database name, no parts, no disk space")
    void healthShowsNoDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist())
                .andExpect(content().string(Matchers.not(Matchers.containsStringIgnoringCase("H2"))));
    }

    @Test
    @DisplayName("Every other actuator address is refused for a visitor, never 200")
    void otherActuatorAddressesAreDenied() throws Exception {
        for (String path : HIDDEN) {
            mockMvc.perform(get(path))
                    .andExpect(status().is(Matchers.not(200)));
        }
    }

    @Test
    @DisplayName("Even staff cannot open the other actuator addresses (403)")
    void staffCannotOpenOtherActuatorAddresses() throws Exception {
        for (String path : HIDDEN) {
            mockMvc.perform(get(path).with(user("staff").roles("ADMIN")))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("Sending to /actuator/health (POST), even with a valid token, is refused with 403")
    void postToHealthIsRefused() throws Exception {
        mockMvc.perform(post("/actuator/health").with(csrf()))
                .andExpect(status().isForbidden());
    }
}
