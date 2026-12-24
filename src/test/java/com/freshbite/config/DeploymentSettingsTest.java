package com.freshbite.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.PropertiesPropertySourceLoader;
import org.springframework.core.env.AbstractEnvironment;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/**
 * The settings a host such as Railway fills in through environment variables
 * (docs/DEPLOY-RAILWAY.md). The properties files are read as they are shipped, in an environment
 * that holds only the variables each test gives, so the machine's own variables never matter and no
 * database is needed.
 */
@DisplayName("Hosting settings come from environment variables, with safe local defaults (SEC-1)")
class DeploymentSettingsTest {

    @Test
    @DisplayName("The site listens on the port the host gives in PORT")
    void portComesFromPort() throws IOException {
        ConfigurableEnvironment env = environment("application.properties", Map.of("PORT", "12345"));

        assertThat(env.getProperty("server.port")).isEqualTo("12345");
    }

    @Test
    @DisplayName("Without PORT the site listens on 8080, as before")
    void portDefaultsTo8080() throws IOException {
        ConfigurableEnvironment env = environment("application.properties", Map.of());

        assertThat(env.getProperty("server.port")).isEqualTo("8080");
    }

    @Test
    @DisplayName("Behind the host's proxy, forwarded https headers are used (native strategy)")
    void forwardedHeadersAreOn() throws IOException {
        ConfigurableEnvironment env = environment("application.properties", Map.of());

        assertThat(env.getProperty("server.forward-headers-strategy")).isEqualTo("native");
    }

    @Test
    @DisplayName("Only the health address is shown, and it never shows details")
    void onlyHealthIsShown() throws IOException {
        ConfigurableEnvironment env = environment("application.properties", Map.of());

        assertThat(env.getProperty("management.endpoints.web.exposure.include")).isEqualTo("health");
        assertThat(env.getProperty("management.endpoint.health.show-details")).isEqualTo("never");
        assertThat(env.getProperty("management.endpoint.health.show-components")).isEqualTo("never");
    }

    @Test
    @DisplayName("MySQL address, user and password come from FRESHBITE_DB_URL, _USERNAME and _PASSWORD")
    void mysqlSettingsComeFromVariables() throws IOException {
        ConfigurableEnvironment env = environment("application-mysql.properties", Map.of(
                "FRESHBITE_DB_URL", "jdbc:mysql://db.example.internal:3307/shop",
                "FRESHBITE_DB_USERNAME", "shop_user",
                "FRESHBITE_DB_PASSWORD", "made-up-test-value"));

        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:mysql://db.example.internal:3307/shop");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("shop_user");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("made-up-test-value");
    }

    @Test
    @DisplayName("Without the URL and user variables, a local MySQL run works as before")
    void mysqlDefaultsAreLocal() throws IOException {
        ConfigurableEnvironment env = environment("application-mysql.properties",
                Map.of("FRESHBITE_DB_PASSWORD", "made-up-test-value"));

        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:mysql://localhost:3306/freshbite");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("freshbite");
    }

    @Test
    @DisplayName("The MySQL password has no value in the file: without FRESHBITE_DB_PASSWORD it cannot be read")
    void mysqlPasswordIsNeverInTheFile() throws IOException {
        ConfigurableEnvironment env = environment("application-mysql.properties", Map.of());
        PropertySource<?> file = load("application-mysql.properties");

        assertThat(file.getProperty("spring.datasource.password")).isEqualTo("${FRESHBITE_DB_PASSWORD}");
        assertThatThrownBy(() -> env.getProperty("spring.datasource.password"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("FRESHBITE_DB_PASSWORD");
    }

    /** An environment with only the given variables and the one properties file, like on the host. */
    private static ConfigurableEnvironment environment(String file, Map<String, Object> variables)
            throws IOException {
        ConfigurableEnvironment env = new AbstractEnvironment() { };
        env.getPropertySources().addFirst(new MapPropertySource("variables", variables));
        env.getPropertySources().addLast(load(file));
        return env;
    }

    private static PropertySource<?> load(String file) throws IOException {
        return new PropertiesPropertySourceLoader().load(file, new ClassPathResource(file)).get(0);
    }
}
