package com.freshbite.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
    @DisplayName("Upload limits (specs/008 research.md R6, as changed by T048): 21 MB per file and per request, and Tomcat reads up to 25 MB to answer politely")
    void uploadLimits() throws IOException {
        assertThat(read(Path.of("src/main/resources/application.properties")))
                .contains("spring.servlet.multipart.max-file-size=21MB")
                .contains("spring.servlet.multipart.max-request-size=21MB")
                .contains("server.tomcat.max-swallow-size=25MB");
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
    @DisplayName("Every sample order in data.sql is plainly fake: sample name, mobile, address, order link and payment id, none awaiting payment (F8, research R8)")
    void sampleOrdersAreFake() throws IOException {
        String sql = read(Path.of("src/main/resources/data.sql"));
        Matcher row = SAMPLE_ORDER_ROW.matcher(sql);
        int rows = 0;
        while (row.find()) {
            rows++;
            String nn = row.group(1);
            String text = row.group();
            assertThat(text).as("sample order " + nn)
                    .contains("'Sample Customer " + Integer.parseInt(nn) + "'")
                    .contains("'+9715000000" + nn + "'")
                    .contains("'Sample address " + Integer.parseInt(nn) + ", Dubai'")
                    .doesNotContain("AWAITING_PAYMENT")
                    .containsPattern("(NULL|'sim_sample_" + nn + "'), [0-9]");
        }
        assertThat(rows).as("sample orders").isEqualTo(28);
        assertThat(countOf(sql, "INSERT INTO customer_order")).as("order inserts").isEqualTo(1);
        assertThat(countOf(sql, "'00000000-0000-4000-8000-0000000000")).as("fake order links")
                .isGreaterThanOrEqualTo(28);
        assertThat(sql.toLowerCase()).as("no real-looking data")
                .doesNotContain("@")
                .doesNotContainPattern("cs_(test|live)_")
                .doesNotContain("awaiting_payment");
    }

    private static final Pattern SAMPLE_ORDER_ROW =
            Pattern.compile("^\\('00000000-0000-4000-8000-0000000000(\\d{2})', '[^\\r\\n]*", Pattern.MULTILINE);

    private static int countOf(String text, String part) {
        int count = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) {
            count++;
        }
        return count;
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
