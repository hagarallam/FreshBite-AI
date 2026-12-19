package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;

/** The one staff account and its start-up rules (F5 FR-001 to FR-004, SC-009; research.md R1). */
@ExtendWith(OutputCaptureExtension.class)
@DisplayName("Staff account: one user 'admin', bcrypt only, password from the environment (F5)")
class StaffAccountConfigTest {

    private static final Pattern PRINTED =
            Pattern.compile("FreshBite staff login for this run: admin / ([A-Za-z0-9]+)");

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(StaffAccountConfig.class);

    @Test
    @DisplayName("The staging profile with no staff password refuses to start, naming the variable and no value")
    void stagingNeedsPassword() {
        runner.withPropertyValues("spring.profiles.active=staging", "freshbite.admin.password=")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("FRESHBITE_ADMIN_PASSWORD");
                });
    }

    @Test
    @DisplayName("The prod profile with no staff password refuses to start")
    void prodNeedsPassword() {
        runner.withPropertyValues("spring.profiles.active=prod").run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisplayName("A local run with no staff password prints one random 24-character password once on the console, not in the log")
    void localRunPrintsPasswordOnce(CapturedOutput output) {
        runner.withPropertyValues("freshbite.admin.password=").run(context -> {
            assertThat(context).hasNotFailed();
            String printed = output.getOut();
            Matcher matcher = PRINTED.matcher(printed);
            assertThat(matcher.find()).as("the password line is printed").isTrue();
            String password = matcher.group(1);
            assertThat(password).hasSize(24).doesNotContainPattern("[0O1lI]");
            assertThat(matcher.find()).as("printed only once").isFalse();
            // A plain console line, not a log line (log lines start with a time stamp and a level).
            assertThat(printed.lines().filter(line -> line.contains(password)).toList())
                    .containsExactly("FreshBite staff login for this run: admin / " + password);

            UserDetails admin = context.getBean(UserDetailsService.class).loadUserByUsername("admin");
            assertThat(context.getBean(PasswordEncoder.class).matches(password, admin.getPassword())).isTrue();
        });
    }

    @Test
    @DisplayName("A set staff password prints nothing, and the user 'admin' with role ADMIN keeps only its bcrypt hash")
    void setPasswordIsHashed(CapturedOutput output) {
        runner.withPropertyValues("freshbite.admin.password=local-staff-only-2026").run(context -> {
            assertThat(output.getOut()).doesNotContain("FreshBite staff login for this run");
            UserDetails admin = context.getBean(UserDetailsService.class).loadUserByUsername("admin");
            assertThat(admin.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_ADMIN");
            assertThat(admin.getPassword()).startsWith("$2").doesNotContain("local-staff-only-2026");
            assertThat(context.getBean(PasswordEncoder.class).matches("local-staff-only-2026", admin.getPassword()))
                    .isTrue();
        });
    }

    @Test
    @DisplayName("No properties file holds a staff password value; the main one only points at FRESHBITE_ADMIN_PASSWORD")
    void noPasswordInFiles() throws IOException {
        for (String file : List.of("application.properties", "application-mysql.properties")) {
            String text = read(file);
            for (String line : text.split("\\R")) {
                if (line.startsWith("freshbite.admin.password")) {
                    assertThat(line).as(file).isEqualTo("freshbite.admin.password=${FRESHBITE_ADMIN_PASSWORD:}");
                }
            }
        }
    }

    private static String read(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
