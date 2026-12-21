package com.freshbite.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The configuration files themselves (SEC-1). Read as text from the project. */
@DisplayName("Configuration files: no secrets")
class ApplicationPropertiesTest {

    @Test
    @DisplayName("The MySQL password comes only from the FRESHBITE_DB_PASSWORD environment variable (SEC-1)")
    void databasePasswordFromEnvironment() throws IOException {
        assertThat(read(Path.of("src/main/resources/application-mysql.properties")))
                .contains("spring.datasource.password=${FRESHBITE_DB_PASSWORD}");
        assertThat(read(Path.of("src/main/resources/application.properties")))
                .doesNotContain("spring.datasource.password");
    }

    private static String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }
}
