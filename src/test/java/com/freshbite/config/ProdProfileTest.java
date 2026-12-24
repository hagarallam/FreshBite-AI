package com.freshbite.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.menu.StartingMenu;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.payment.PaymentGateway;
import com.freshbite.payment.SimulatedPaymentGateway;
import com.freshbite.payment.StripePaymentGateway;

/**
 * The whole application in the {@code prod} profile against a running server (Lab 6.4). The
 * database is H2 in MySQL mode standing in for MySQL, created from the real db/mysql/schema.sql by
 * the prod settings; every value below is made up, and no request reaches Stripe.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "FRESHBITE_DB_URL=jdbc:h2:mem:freshbite-prod-profile;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "FRESHBITE_DB_USERNAME=sa",
        "FRESHBITE_DB_PASSWORD=made-up-db-password",
        "FRESHBITE_ADMIN_PASSWORD=made-up-staff-password",
        "FRESHBITE_STRIPE_SECRET_KEY=sk_test_madeUpForTestsOnly",
        "FRESHBITE_STRIPE_WEBHOOK_SECRET=made-up-webhook-secret",
        "freshbite.jobs.unpaid-orders.enabled=false"})
@ActiveProfiles("prod")
@DisplayName("The prod profile: health check, no technical details, behind a proxy, empty database (Lab 6.4)")
class ProdProfileTest {

    private static final String[] TECHNICAL_TEXT = {"Exception", "at com.", "SQL", "Whitelabel", "jdbc"};

    @LocalServerPort
    private int port;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private Environment environment;

    @Autowired
    private MenuItemRepository dishes;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerAccountRepository customers;

    @Autowired
    private StartingMenu startingMenu;

    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .build();

    @Test
    @DisplayName("GET /actuator/health is public and answers exactly {\"status\":\"UP\"}")
    void healthUp() throws Exception {
        // As a provider's health check asks (no Accept header), and as a browser opens it.
        for (String accept : List.of("", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")) {
            HttpRequest.Builder request = HttpRequest.newBuilder(uri("/actuator/health")).GET();
            if (!accept.isEmpty()) {
                request.header("Accept", accept);
            }
            HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).as(accept).isEqualTo(200);
            assertThat(response.body()).as(accept).isEqualTo("{\"status\":\"UP\"}");
            assertThat(response.headers().firstValue("Set-Cookie")).as("no session for a health check").isEmpty();
        }
    }

    @Test
    @DisplayName("Nothing else under /actuator is reachable, and nothing leaks details (components, database, settings)")
    void otherActuatorAddressesClosed() throws Exception {
        for (String path : List.of("/actuator", "/actuator/health/db", "/actuator/health/diskSpace",
                "/actuator/health/liveness", "/actuator/info", "/actuator/env", "/actuator/beans",
                "/actuator/configprops", "/actuator/mappings", "/actuator/metrics", "/actuator/loggers",
                "/actuator/heapdump", "/actuator/threaddump", "/actuator/shutdown")) {
            HttpResponse<String> response = get(path);

            assertThat(response.statusCode()).as(path).isIn(403, 404);
            assertThat(response.body()).as(path)
                    .doesNotContain("\"status\"", "\"components\"", "\"details\"", "diskSpace", "jdbc",
                            "FRESHBITE_", "made-up", "_links");
        }
        HttpResponse<String> post = client.send(HttpRequest.newBuilder(uri("/actuator/health"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertThat(post.statusCode()).as("POST /actuator/health").isNotEqualTo(200);
    }

    @Test
    @DisplayName("The tables are created on an empty database and the starting menu is added; no fake sample orders or customers")
    void emptyDatabaseGetsTablesAndMenu() throws Exception {
        assertThat(dishes.count()).isEqualTo(28);
        assertThat(orders.count()).isZero();
        assertThat(customers.count()).isZero();

        HttpResponse<String> menu = get("/");
        assertThat(menu.statusCode()).isEqualTo(200);
        assertThat(menu.body()).contains("Koshari").contains("Basbousa");
    }

    @Test
    @DisplayName("Starting again on a database that already has dishes never adds them a second time")
    void startingMenuOnlyOnce() throws Exception {
        long before = dishes.count();
        startingMenu.run(null);

        assertThat(dishes.count()).isEqualTo(before).isPositive();
    }

    @Test
    @DisplayName("There is no practice payment page: card payments use Stripe Checkout only")
    void noPracticePaymentPage() throws Exception {
        assertThat(context.getBean(PaymentGateway.class)).isInstanceOf(StripePaymentGateway.class);
        assertThat(context.getBeanNamesForType(SimulatedPaymentGateway.class)).isEmpty();

        HttpResponse<String> response = get("/payment/simulated/sim_x");
        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).doesNotContain("practice", "Practice");
    }

    @Test
    @DisplayName("Behind the provider's proxy, the site's own address is the visitor's https:// address")
    void forwardedHeadersTrusted() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri("/test-proxy/base-url"))
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "freshbite-staging.example.test")
                .header("X-Forwarded-Port", "443")
                .GET()
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("https://freshbite-staging.example.test");
    }

    @Test
    @DisplayName("The session cookie is Secure and HttpOnly")
    void secureSessionCookie() throws Exception {
        HttpResponse<String> response = get("/login");

        assertThat(response.statusCode()).isEqualTo(200);
        String cookie = response.headers().allValues("Set-Cookie").stream()
                .filter(c -> c.startsWith("JSESSIONID=")).findFirst().orElseThrow();
        assertThat(cookie).contains("Secure").contains("HttpOnly").contains("SameSite=Lax");
    }

    @Test
    @DisplayName("An order link that does not exist shows the friendly 404 page without technical details")
    void friendlyErrorPage() throws Exception {
        HttpResponse<String> response = get("/orders/does-not-exist");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).contains("Order not found.").contains("Back to the menu")
                .doesNotContain(TECHNICAL_TEXT);

        HttpResponse<String> denied = get("/no-such-page");
        assertThat(denied.statusCode()).isEqualTo(403);
        assertThat(denied.body()).contains("Sorry, you can't do that").doesNotContain(TECHNICAL_TEXT);
    }

    @Test
    @DisplayName("Error details are switched off and SQL is never logged")
    void noDetailsNoSqlLogging() {
        assertThat(environment.getProperty("server.error.include-stacktrace")).isEqualTo("never");
        assertThat(environment.getProperty("server.error.include-message")).isEqualTo("never");
        assertThat(environment.getProperty("spring.jpa.show-sql")).isEqualTo("false");
        assertThat(LoggerFactory.getLogger("org.hibernate.SQL").isDebugEnabled()).isFalse();
        assertThat(LoggerFactory.getLogger("org.hibernate.orm.jdbc.bind").isTraceEnabled()).isFalse();
    }

    @Test
    @DisplayName("The database settings come from FRESHBITE_DB_*, with TLS required for MySQL")
    void databaseFromEnvironment() {
        assertThat(environment.getProperty("spring.datasource.url")).startsWith("jdbc:h2:mem:freshbite-prod-profile");
        assertThat(environment.getProperty("spring.datasource.username")).isEqualTo("sa");
        assertThat(environment.getProperty("spring.datasource.hikari.data-source-properties.sslMode"))
                .isEqualTo("REQUIRED");
        assertThat(environment.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri(path))
                .header("Accept", "text/html")
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    /** A test-only page that shows the site address the app builds links with (as CheckoutController does). */
    @TestConfiguration
    static class ProxyProbeConfig {

        @Bean
        ProxyProbeController proxyProbeController() {
            return new ProxyProbeController();
        }

        @Bean
        @Order(0)
        SecurityFilterChain testProxyChain(HttpSecurity http) throws Exception {
            http.securityMatcher("/test-proxy/**")
                    .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
            return http.build();
        }
    }

    @RestController
    static class ProxyProbeController {

        @GetMapping("/test-proxy/base-url")
        String baseUrl() {
            return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        }
    }
}
