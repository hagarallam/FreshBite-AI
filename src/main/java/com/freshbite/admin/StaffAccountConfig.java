package com.freshbite.admin;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

/**
 * The one staff account (F5 FR-001 to FR-004, FR-008; data-model.md "Staff account"; research.md
 * R1). Username {@code admin}, role ADMIN, and only the bcrypt hash of
 * {@code FRESHBITE_ADMIN_PASSWORD}; the plain password is not kept in any field (SEC-2). There is
 * no staff table (REQUIREMENTS section 7).
 */
@Configuration
public class StaffAccountConfig {

    public static final String USERNAME = "admin";
    static final String PASSWORD_PROPERTY = "freshbite.admin.password";

    /** Letters and digits without the look-alikes 0 O 1 l I. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final int GENERATED_LENGTH = 24;
    /** bcrypt reads at most 72 bytes of a password. */
    private static final int BCRYPT_MAX_BYTES = 72;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public UserDetailsService staffUsers(Environment environment, PasswordEncoder passwordEncoder) {
        return new InMemoryUserDetailsManager(User.withUsername(USERNAME)
                .password(passwordEncoder.encode(staffPassword(environment)))
                .roles("ADMIN")
                .build());
    }

    /**
     * The password from the environment. Empty: the staging and prod profiles refuse to start
     * (FR-003); any other run gets a random one, printed once on the console and never sent to the
     * logger, so it never reaches a log file (FR-004, PRI-3).
     */
    private static String staffPassword(Environment environment) {
        String password = environment.getProperty(PASSWORD_PROPERTY, "");
        if (password.isBlank()) {
            if (environment.acceptsProfiles(Profiles.of("staging | prod"))) {
                throw new IllegalStateException(
                        "FRESHBITE_ADMIN_PASSWORD must be set in the staging and prod profiles");
            }
            password = randomPassword();
            System.out.println("FreshBite staff login for this run: " + USERNAME + " / " + password);
            return password;
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new IllegalStateException("FRESHBITE_ADMIN_PASSWORD must be at most 72 bytes long");
        }
        return password;
    }

    private static String randomPassword() {
        SecureRandom random = new SecureRandom();
        StringBuilder password = new StringBuilder(GENERATED_LENGTH);
        for (int i = 0; i < GENERATED_LENGTH; i++) {
            password.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return password.toString();
    }
}
