package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.AccountFieldRules;
import com.freshbite.account.AccountFixtures;
import com.freshbite.account.AccountOrderFixtures;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerLoginService;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.common.UserMessages;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** Staff reset a customer's password (F5, F6 US7; plan.md test plan "Staff reset rules"; research.md R13). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Staff reset: a readable 12-character temporary password, valid 24 hours, lock cleared, nothing else changed")
class CustomerPasswordResetServiceTest {

    private static final Instant TEN = Instant.parse("2026-12-18T10:00:00Z");
    private static final String READABLE = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

    @Autowired
    private CustomerPasswordResetService resets;

    @Autowired
    private CustomerLoginService login;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerOrderRepository orders;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MutableClock clock;

    @Autowired
    private JdbcTemplate jdbc;

    private CustomerAccount sara;

    @AfterEach
    void resetClock() {
        clock.set(MutableClockConfig.START); // the clock is shared with other test classes
    }

    @BeforeEach
    void setUp() {
        orders.deleteAll();
        accounts.deleteAll();
        clock.set(TEN);
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    private CustomerAccount reload() {
        return accounts.findById(sara.getId()).orElseThrow();
    }

    private String reset() {
        return resets.reset("sara@example.com").orElseThrow().password();
    }

    @Test
    @DisplayName("The lookup finds the account by its email, trimmed and in any case; an unknown email finds nothing")
    void find() {
        assertThat(resets.find("  Sara@Example.COM ")).contains("sara@example.com");
        assertThat(resets.find("nobody@example.com")).isEmpty();
        assertThat(resets.find("")).isEmpty();
        assertThat(resets.find(null)).isEmpty();
        assertThat(resets.find("x".repeat(300) + "@example.com")).isEmpty();
    }

    @RepeatedTest(20)
    @DisplayName("The temporary password has 12 easy-to-read characters, a letter and a digit, and passes the F6 rule")
    void readablePassword() {
        String password = reset();

        assertThat(password).hasSize(12);
        assertThat(password.chars()).allMatch(c -> READABLE.indexOf(c) >= 0);
        assertThat(password).containsPattern("[A-Za-z]").containsPattern("[2-9]")
                .doesNotContainPattern("[IlOo01]");
        assertThat(AccountFieldRules.passwordOk(password)).isTrue();
    }

    @Test
    @DisplayName("Two resets give different passwords")
    void differentEachTime() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            seen.add(reset());
        }
        assertThat(seen).hasSize(10);
    }

    @Test
    @DisplayName("The reset stores a new hash, asks for a new password, expires in 24 hours and clears the lock and the count")
    void resetChangesTheAccount() {
        CustomerAccount locked = reload();
        locked.recordFailure(1, TEN.plus(Duration.ofMinutes(15)));
        locked.recordFailure(5, TEN.plus(Duration.ofMinutes(15)));
        accounts.saveAndFlush(locked);
        String oldHash = sara.getPasswordHash();

        String password = reset();
        CustomerAccount after = reload();

        assertThat(after.getPasswordHash()).isNotEqualTo(oldHash).startsWith("$2");
        assertThat(hasher.matches(password, after.getPasswordHash())).isTrue();
        assertThat(after.isMustChooseNewPassword()).isTrue();
        assertThat(after.getTempPasswordExpiresAt()).isEqualTo(TEN.plus(Duration.ofHours(24)));
        assertThat(after.getFailedAttempts()).isZero();
        assertThat(after.getLockedUntil()).isNull();
    }

    @Test
    @DisplayName("The answer names the account and gives the one-time text to read to the customer")
    void answerText() {
        CustomerPasswordResetService.TemporaryPassword answer = resets.reset(" SARA@example.com").orElseThrow();

        assertThat(answer.email()).isEqualTo("sara@example.com");
        assertThat(answer.message()).isEqualTo(UserMessages.temporaryPassword("sara@example.com", answer.password()))
                .isEqualTo("Temporary password for sara@example.com: " + answer.password()
                        + ". Read it to the customer now. It is shown only once and works for 24 hours.");
    }

    @Test
    @DisplayName("Name, email, mobile, default address, sign-up time and orders stay as they were")
    void nothingElseChanges() {
        CustomerOrder order = new AccountOrderFixtures(orders).owned(sara, AccountOrderFixtures.PLACED);

        reset();
        CustomerAccount after = reload();

        assertThat(after.getName()).isEqualTo(AccountFixtures.NAME);
        assertThat(after.getEmail()).isEqualTo("sara@example.com");
        assertThat(after.getMobile()).isEqualTo(AccountFixtures.MOBILE);
        assertThat(after.getDefaultAddress()).isEqualTo(AccountFixtures.ADDRESS);
        assertThat(after.getCreatedAt()).isEqualTo(AccountFixtures.CREATED);
        CustomerOrder same = orders.findById(order.getId()).orElseThrow();
        assertThat(same.getCustomerId()).isEqualTo(sara.getId());
        assertThat(same.getStatus()).isEqualTo(order.getStatus());
    }

    @Test
    @DisplayName("An unknown email resets nothing and changes no account")
    void unknownEmail() {
        String hash = sara.getPasswordHash();

        assertThat(resets.reset("nobody@example.com")).isEmpty();
        assertThat(resets.reset("")).isEmpty();
        assertThat(resets.reset(null)).isEmpty();
        assertThat(reload().getPasswordHash()).isEqualTo(hash);
        assertThat(reload().isMustChooseNewPassword()).isFalse();
    }

    @Test
    @DisplayName("After two resets only the second temporary password logs in; the old password no longer does")
    void secondResetWins() {
        String first = reset();
        String second = reset();

        assertThat(login.check("sara@example.com", AccountFixtures.PASSWORD)).isEqualTo(CustomerLoginService.Result.WRONG);
        assertThat(login.check("sara@example.com", first)).isEqualTo(CustomerLoginService.Result.WRONG);
        assertThat(login.check("sara@example.com", second)).isInstanceOf(CustomerLoginService.Result.Success.class);
    }

    @Test
    @DisplayName("No stored column holds the plain temporary password (SC-012)")
    void plainPasswordNeverStored() {
        String password = reset();

        List<Map<String, Object>> rows = jdbc.queryForList("select * from customer where id = ?", sara.getId());
        assertThat(rows).hasSize(1);
        rows.get(0).values().forEach(value -> assertThat(String.valueOf(value)).doesNotContain(password));
    }
}
