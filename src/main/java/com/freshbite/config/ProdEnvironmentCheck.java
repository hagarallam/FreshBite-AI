package com.freshbite.config;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.util.StringUtils;

/**
 * The {@code prod} profile's start-up check (Lab 6.4, SEC-1). Before anything else starts, it
 * refuses to start when a required environment variable is missing or empty, and names every
 * missing one in a single message, so a wrong setting in the cloud provider is found in one go.
 * It never prints a value, only names.
 *
 * <p>Required in {@code prod}: the database ({@code FRESHBITE_DB_URL}, {@code FRESHBITE_DB_USERNAME},
 * {@code FRESHBITE_DB_PASSWORD}), the staff password ({@code FRESHBITE_ADMIN_PASSWORD}) and Stripe
 * ({@code FRESHBITE_STRIPE_SECRET_KEY}, {@code FRESHBITE_STRIPE_WEBHOOK_SECRET}): there is no
 * practice payment page in production, and production confirms payments with the webhook too
 * (docs/REQUIREMENTS.md F4). The database URL must not switch TLS off. Other profiles are not
 * checked here. Registered in {@code META-INF/spring.factories}; the message is printed by
 * {@link MissingEnvironmentFailureAnalyzer} without a stack trace.
 */
public class ProdEnvironmentCheck implements EnvironmentPostProcessor, Ordered {

    public static final String PROD = "prod";

    /** Every variable the prod profile needs, in the order docs/ENVIRONMENT.md lists them. */
    public static final List<String> REQUIRED = List.of(
            "FRESHBITE_DB_URL",
            "FRESHBITE_DB_USERNAME",
            "FRESHBITE_DB_PASSWORD",
            "FRESHBITE_ADMIN_PASSWORD",
            "FRESHBITE_STRIPE_SECRET_KEY",
            "FRESHBITE_STRIPE_WEBHOOK_SECRET");

    /** URL options of MySQL Connector/J that turn TLS off; written in lower case. */
    private static final List<String> TLS_OFF = List.of("sslmode=disabled", "usessl=false");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        check(environment);
    }

    /** Throws {@link MissingEnvironmentException} when the prod profile is active and a setting is wrong. */
    static void check(Environment environment) {
        if (!environment.acceptsProfiles(Profiles.of(PROD))) {
            return;
        }
        List<String> missing = new ArrayList<>();
        for (String name : REQUIRED) {
            if (!StringUtils.hasText(environment.getProperty(name))) {
                missing.add(name);
            }
        }
        if (!missing.isEmpty()) {
            throw new MissingEnvironmentException(missing);
        }
        String url = environment.getProperty("FRESHBITE_DB_URL", "").toLowerCase(Locale.ROOT).replace(" ", "");
        if (TLS_OFF.stream().anyMatch(url::contains)) {
            throw new IllegalStateException("FRESHBITE_DB_URL switches TLS off (sslMode=DISABLED or useSSL=false). "
                    + "The prod profile needs an encrypted connection to MySQL: remove that option.");
        }
    }

    /** After the profiles and the application*.properties files are known. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
