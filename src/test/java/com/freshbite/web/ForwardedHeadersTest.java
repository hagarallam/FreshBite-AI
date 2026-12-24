package com.freshbite.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Behind the host's HTTPS proxy, the site's own address (used for the Stripe return and cancel
 * links, CheckoutController.baseUrl()) must start with https:// (docs/DEPLOY-RAILWAY.md,
 * specs/002-checkout-and-payment/research.md R5). Checked on a running Tomcat, because the forwarded
 * headers are read by Tomcat itself. The test runs on this machine, so the request comes from a
 * trusted internal address (127.0.0.1), like the host's proxy.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Behind the host's HTTPS proxy, the site's address starts with https://")
class ForwardedHeadersTest {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    @Test
    @DisplayName("With X-Forwarded-Proto: https from the proxy, the payment links use https://")
    void forwardedHttpsIsUsed() throws Exception {
        String baseUrl = baseUrl("https");

        assertThat(baseUrl).startsWith("https://localhost");
    }

    @Test
    @DisplayName("Without forwarded headers (a local run), the address stays http:// with the real port")
    void plainRequestStaysHttp() throws Exception {
        String baseUrl = baseUrl(null);

        assertThat(baseUrl).isEqualTo("http://localhost:" + port);
    }

    private String baseUrl(String forwardedProto) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/test-base-url"))
                .GET();
        if (forwardedProto != null) {
            request.header("X-Forwarded-Proto", forwardedProto);
        }
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        return response.body();
    }

    /** A test-only page that answers with the site's address, built as CheckoutController builds it. */
    @TestConfiguration
    static class BaseUrlConfig {

        @Bean
        BaseUrlController baseUrlController() {
            return new BaseUrlController();
        }

        @Bean
        @Order(0)
        SecurityFilterChain testBaseUrlChain(HttpSecurity http) throws Exception {
            http.securityMatcher("/test-base-url")
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }
    }

    @RestController
    static class BaseUrlController {

        @GetMapping("/test-base-url")
        String baseUrl() {
            return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        }
    }
}
