package com.freshbite.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The configuration files themselves (SEC-1, research.md R3, R12). Read as text from the project. */
@DisplayName("Configuration files: no secrets, private sessions, the right lock settings")
class ApplicationPropertiesTest {

    @Test
    @DisplayName("No properties file contains a Stripe key or webhook secret (SEC-1)")
    void noSecretsInPropertiesFiles() throws IOException {
        for (Path file : propertiesFiles()) {
            assertThat(read(file)).as(file.toString())
                    .doesNotContainPattern("(sk|rk)_(test|live)_[A-Za-z0-9]")
                    .doesNotContainPattern("whsec_[A-Za-z0-9]");
        }
    }

    @Test
    @DisplayName("Sessions travel only in a SameSite=Lax cookie, never in links")
    void sessionCookieOnly() throws IOException {
        String properties = read(Path.of("src/main/resources/application.properties"));

        assertThat(properties).contains("server.servlet.session.tracking-modes=cookie")
                .contains("server.servlet.session.cookie.same-site=lax");
    }

    @Test
    @DisplayName("A session ends after 30 minutes without a request (customers and the cart, F6 FR-018)")
    void sessionTimeoutThirtyMinutes() throws IOException {
        assertThat(read(Path.of("src/main/resources/application.properties")))
                .contains("server.servlet.session.timeout=30m");
    }

    @Test
    @DisplayName("The H2 lock wait is set for local runs and replaced in the mysql profile")
    void lockTimeoutOnlyForH2() throws IOException {
        assertThat(read(Path.of("src/main/resources/application.properties")))
                .contains("spring.datasource.hikari.connection-init-sql=SET LOCK_TIMEOUT 10000");
        assertThat(read(Path.of("src/main/resources/application-mysql.properties")))
                .contains("spring.datasource.hikari.connection-init-sql=SELECT 1")
                .doesNotContain("LOCK_TIMEOUT 10000");
    }

    @Test
    @DisplayName("The sample data has dishes only: no orders (data.sql)")
    void sampleDataHasNoOrders() throws IOException {
        assertThat(read(Path.of("src/main/resources/data.sql")).toLowerCase())
                .doesNotContain("customer_order").doesNotContain("order_line");
    }

    private static List<Path> propertiesFiles() throws IOException {
        try (Stream<Path> main = Files.walk(Path.of("src/main/resources"));
                Stream<Path> test = Files.walk(Path.of("src/test/resources"))) {
            return Stream.concat(main, test).filter(p -> p.toString().endsWith(".properties")).toList();
        }
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
