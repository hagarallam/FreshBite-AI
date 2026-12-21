package com.freshbite.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The configuration files themselves (SEC-1, research.md R12). Read as text from the project. */
@DisplayName("Configuration files: no secrets, private sessions")
class ApplicationPropertiesTest {

    @Test
    @DisplayName("The MySQL password comes only from the FRESHBITE_DB_PASSWORD environment variable (SEC-1)")
    void databasePasswordFromEnvironment() throws IOException {
        assertThat(read(Path.of("src/main/resources/application-mysql.properties")))
                .contains("spring.datasource.password=${FRESHBITE_DB_PASSWORD}");
        assertThat(read(Path.of("src/main/resources/application.properties")))
                .doesNotContain("spring.datasource.password");
    }

    @Test
    @DisplayName("Sessions travel only in a SameSite=Lax cookie, never in links")
    void sessionCookieOnly() throws IOException {
        String properties = read(Path.of("src/main/resources/application.properties"));

        assertThat(properties).contains("server.servlet.session.tracking-modes=cookie")
                .contains("server.servlet.session.cookie.same-site=lax");
    }

    @Test
    @DisplayName("A session (the cart) ends after 30 minutes without a request (FR-008)")
    void sessionTimeoutThirtyMinutes() throws IOException {
        assertThat(read(Path.of("src/main/resources/application.properties")))
                .contains("server.servlet.session.timeout=30m");
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
