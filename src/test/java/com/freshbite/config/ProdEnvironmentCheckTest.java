package com.freshbite.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;

import com.freshbite.FreshBiteApplication;

/** Lab 6.4: the prod profile refuses to start without its environment variables, and says which ones. */
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("The prod profile's start-up check: every required environment variable, named in one clear message")
class ProdEnvironmentCheckTest {

    /** Made-up values; none of them is a real password, key or address. */
    private static final Map<String, String> ALL = Map.of(
            "FRESHBITE_DB_URL", "jdbc:mysql://db.example.test:3306/freshbite_staging",
            "FRESHBITE_DB_USERNAME", "freshbite_app",
            "FRESHBITE_DB_PASSWORD", "made-up-db-password",
            "FRESHBITE_ADMIN_PASSWORD", "made-up-staff-password",
            "FRESHBITE_STRIPE_SECRET_KEY", "sk_test_madeUpForTestsOnly",
            "FRESHBITE_STRIPE_WEBHOOK_SECRET", "made-up-webhook-secret");

    private static MockEnvironment prod(Map<String, String> values) {
        MockEnvironment environment = new MockEnvironment();
        values.forEach(environment::setProperty);
        environment.setActiveProfiles("prod");
        return environment;
    }

    private static Map<String, String> allBut(String... names) {
        Map<String, String> values = new HashMap<>(ALL);
        for (String name : names) {
            values.remove(name);
        }
        return values;
    }

    @Test
    @DisplayName("The required list is exactly the database, the staff password and the two Stripe values")
    void requiredList() {
        assertThat(ProdEnvironmentCheck.REQUIRED).containsExactly("FRESHBITE_DB_URL", "FRESHBITE_DB_USERNAME",
                "FRESHBITE_DB_PASSWORD", "FRESHBITE_ADMIN_PASSWORD", "FRESHBITE_STRIPE_SECRET_KEY",
                "FRESHBITE_STRIPE_WEBHOOK_SECRET");
    }

    @Test
    @DisplayName("prod with every variable set passes the check")
    void allSet() {
        assertThatNoException().isThrownBy(() -> ProdEnvironmentCheck.check(prod(ALL)));
    }

    @Test
    @DisplayName("prod with nothing set names all six variables")
    void nothingSet() {
        assertThatThrownBy(() -> ProdEnvironmentCheck.check(prod(Map.of())))
                .isInstanceOfSatisfying(MissingEnvironmentException.class, e -> assertThat(e.missing())
                        .containsExactlyElementsOf(ProdEnvironmentCheck.REQUIRED))
                .hasMessageContaining("FreshBite cannot start in the prod profile")
                .hasMessageContaining("docs/ENVIRONMENT.md");
    }

    @Test
    @DisplayName("Each variable alone, when missing, stops the start and is named")
    void eachOneMissing() {
        for (String name : ProdEnvironmentCheck.REQUIRED) {
            assertThatThrownBy(() -> ProdEnvironmentCheck.check(prod(allBut(name))))
                    .as(name)
                    .isInstanceOfSatisfying(MissingEnvironmentException.class,
                            e -> assertThat(e.missing()).containsExactly(name));
        }
    }

    @Test
    @DisplayName("An empty or blank value counts as missing (FRESHBITE_DB_PASSWORD, FRESHBITE_ADMIN_PASSWORD)")
    void blankIsMissing() {
        Map<String, String> values = new HashMap<>(ALL);
        values.put("FRESHBITE_DB_PASSWORD", "");
        values.put("FRESHBITE_ADMIN_PASSWORD", "   ");

        assertThatThrownBy(() -> ProdEnvironmentCheck.check(prod(values)))
                .isInstanceOfSatisfying(MissingEnvironmentException.class, e -> assertThat(e.missing())
                        .containsExactly("FRESHBITE_DB_PASSWORD", "FRESHBITE_ADMIN_PASSWORD"));
    }

    @Test
    @DisplayName("The message names the variables but never shows a value")
    void noValuesInMessage() {
        assertThatThrownBy(() -> ProdEnvironmentCheck.check(prod(allBut("FRESHBITE_DB_URL"))))
                .hasMessageContaining("FRESHBITE_DB_URL")
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain("made-up", "madeUpForTestsOnly",
                        "freshbite_app"));
    }

    @Test
    @DisplayName("A database URL that switches TLS off is refused (sslMode=DISABLED, useSSL=false)")
    void tlsOffRefused() {
        for (String url : List.of("jdbc:mysql://db.example.test:3306/freshbite?sslMode=DISABLED",
                "jdbc:mysql://db.example.test:3306/freshbite?useSSL=false&serverTimezone=UTC")) {
            Map<String, String> values = new HashMap<>(ALL);
            values.put("FRESHBITE_DB_URL", url);

            assertThatThrownBy(() -> ProdEnvironmentCheck.check(prod(values))).as(url)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("TLS");
        }
    }

    @Test
    @DisplayName("Other profiles are not checked: a local run needs none of these variables")
    void otherProfilesUnchecked() {
        assertThatNoException().isThrownBy(() -> ProdEnvironmentCheck.check(new MockEnvironment()));
        MockEnvironment mysql = new MockEnvironment();
        mysql.setActiveProfiles("mysql");
        assertThatNoException().isThrownBy(() -> ProdEnvironmentCheck.check(mysql));
    }

    @Test
    @DisplayName("The failure report says what is missing and what to do, without the values")
    void failureAnalysis() {
        FailureAnalysis analysis = new MissingEnvironmentFailureAnalyzer().analyze(
                new MissingEnvironmentException(List.of("FRESHBITE_DB_PASSWORD")));

        assertThat(analysis.getDescription()).contains("FRESHBITE_DB_PASSWORD").contains("missing or empty");
        assertThat(analysis.getAction()).contains("docs/ENVIRONMENT.md");
    }

    @Test
    @DisplayName("Starting the real application with the prod profile and missing variables fails before any database or web server, and the log names them without a stack trace")
    void realStartRefused(CapturedOutput output) {
        SpringApplication application = new SpringApplicationBuilder(FreshBiteApplication.class)
                .web(WebApplicationType.NONE)
                .profiles("prod")
                .properties(Map.of("FRESHBITE_DB_URL", "jdbc:mysql://db.example.test:3306/freshbite_staging",
                        "FRESHBITE_DB_USERNAME", "freshbite_app",
                        "FRESHBITE_STRIPE_SECRET_KEY", "sk_test_madeUpForTestsOnly",
                        "FRESHBITE_STRIPE_WEBHOOK_SECRET", "made-up-webhook-secret"))
                .build();
        // No system environment or system properties, so this test does not depend on the machine.
        application.setEnvironment(new StandardEnvironment() {
            @Override
            protected void customizePropertySources(MutablePropertySources propertySources) {
            }
        });

        assertThatThrownBy(() -> application.run().close())
                .isInstanceOfSatisfying(MissingEnvironmentException.class, e -> assertThat(e.missing())
                        .containsExactly("FRESHBITE_DB_PASSWORD", "FRESHBITE_ADMIN_PASSWORD"));

        assertThat(output.getAll())
                .contains("APPLICATION FAILED TO START")
                .contains("FRESHBITE_DB_PASSWORD, FRESHBITE_ADMIN_PASSWORD")
                .doesNotContain("at com.freshbite", "madeUpForTestsOnly", "made-up-webhook-secret");
    }
}
