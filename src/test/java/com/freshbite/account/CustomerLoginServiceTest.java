package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** The login check and the 5-tries lock (F6 US2; research.md R3). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Customer login: the right password gets in, 5 wrong ones in a row lock the account for 15 minutes (F6)")
class CustomerLoginServiceTest {

    private static final Instant TEN = Instant.parse("2026-12-18T10:00:00Z");

    @Autowired
    private CustomerLoginService login;

    @Autowired
    private CustomerAccountRepository accounts;

    @MockitoSpyBean
    private CustomerPasswordHasher hasher;

    @Autowired
    private MutableClock clock;

    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        clock.set(TEN);
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    private CustomerAccount reload() {
        return accounts.findById(sara.getId()).orElseThrow();
    }

    private void wrong(int times) {
        for (int i = 0; i < times; i++) {
            login.check("sara@example.com", "Wrong2026pass");
        }
    }

    @Test
    @DisplayName("The right email and password log in and the wrong-password count is 0")
    void rightPassword() {
        CustomerLoginService.Result result = login.check("sara@example.com", AccountFixtures.PASSWORD);

        assertThat(result).isInstanceOf(CustomerLoginService.Result.Success.class);
        assertThat(((CustomerLoginService.Result.Success) result).account().getId()).isEqualTo(sara.getId());
        assertThat(reload().getFailedAttempts()).isZero();
    }

    @Test
    @DisplayName("The email is matched after removing spaces and ignoring upper and lower case")
    void emailAnyCase() {
        assertThat(login.check("  SARA@Example.com ", AccountFixtures.PASSWORD))
                .isInstanceOf(CustomerLoginService.Result.Success.class);
    }

    @Test
    @DisplayName("A wrong password is refused and counted once")
    void wrongPassword() {
        assertThat(login.check("sara@example.com", "Wrong2026pass")).isEqualTo(CustomerLoginService.Result.WRONG);
        assertThat(reload().getFailedAttempts()).isEqualTo(1);
    }

    @Test
    @DisplayName("An unknown email gets the same answer as a wrong password, and a bcrypt check still runs")
    void unknownEmail() {
        clearInvocations(hasher);

        assertThat(login.check("nobody@example.com", AccountFixtures.PASSWORD))
                .isEqualTo(CustomerLoginService.Result.WRONG);
        verify(hasher).matches(eq(AccountFixtures.PASSWORD), eq(CustomerPasswordHasher.DUMMY_HASH));
    }

    @Test
    @DisplayName("A missing email or password is refused as wrong")
    void missingValues() {
        assertThat(login.check(null, AccountFixtures.PASSWORD)).isEqualTo(CustomerLoginService.Result.WRONG);
        assertThat(login.check("sara@example.com", null)).isEqualTo(CustomerLoginService.Result.WRONG);
        assertThat(login.check("", "")).isEqualTo(CustomerLoginService.Result.WRONG);
    }

    @Test
    @DisplayName("4 wrong passwords in a row do not lock: the right password still gets in")
    void fourWrongStillOpen() {
        wrong(4);
        assertThat(reload().getFailedAttempts()).isEqualTo(4);
        assertThat(reload().getLockedUntil()).isNull();

        assertThat(login.check("sara@example.com", AccountFixtures.PASSWORD))
                .isInstanceOf(CustomerLoginService.Result.Success.class);
    }

    @Test
    @DisplayName("The 5th wrong password in a row locks the account for 15 minutes and already gets the lock answer")
    void fifthWrongLocks() {
        wrong(4);

        assertThat(login.check("sara@example.com", "Wrong2026pass")).isEqualTo(CustomerLoginService.Result.LOCKED);
        assertThat(reload().getLockedUntil()).isEqualTo(TEN.plus(Duration.ofMinutes(15)));
        assertThat(reload().getFailedAttempts()).isZero();
    }

    @Test
    @DisplayName("While locked, even the right password gets the lock answer")
    void lockedRightPassword() {
        wrong(5);
        clock.advance(Duration.ofMinutes(5));

        assertThat(login.check("sara@example.com", AccountFixtures.PASSWORD))
                .isEqualTo(CustomerLoginService.Result.LOCKED);
    }

    @Test
    @DisplayName("Tries during the lock are not counted and do not make it longer: locked at 10:00, tries at 10:05 and 10:14, open at 10:15")
    void triesDuringLockNotCounted() {
        wrong(5);
        clock.set(TEN.plus(Duration.ofMinutes(5)));
        assertThat(login.check("sara@example.com", "Wrong2026pass")).isEqualTo(CustomerLoginService.Result.LOCKED);
        clock.set(TEN.plus(Duration.ofMinutes(14)));
        assertThat(login.check("sara@example.com", AccountFixtures.PASSWORD))
                .isEqualTo(CustomerLoginService.Result.LOCKED);

        assertThat(reload().getLockedUntil()).isEqualTo(TEN.plus(Duration.ofMinutes(15)));
        assertThat(reload().getFailedAttempts()).isZero();

        clock.set(TEN.plus(Duration.ofMinutes(15)));
        assertThat(login.check("sara@example.com", AccountFixtures.PASSWORD))
                .isInstanceOf(CustomerLoginService.Result.Success.class);
        assertThat(reload().getLockedUntil()).isNull();
    }

    @Test
    @DisplayName("After the lock ends the count starts again at 0: one wrong password is not a new lock")
    void countRestartsAfterLock() {
        wrong(5);
        clock.set(TEN.plus(Duration.ofMinutes(15)));

        assertThat(login.check("sara@example.com", "Wrong2026pass")).isEqualTo(CustomerLoginService.Result.WRONG);
        assertThat(reload().getFailedAttempts()).isEqualTo(1);
        assertThat(reload().getLockedUntil()).isNull();
    }

    @Test
    @DisplayName("3 wrong passwords and then the right one: the count goes back to 0")
    void rightPasswordResetsCount() {
        wrong(3);

        login.check("sara@example.com", AccountFixtures.PASSWORD);

        assertThat(reload().getFailedAttempts()).isZero();
    }

    @Test
    @DisplayName("Wrong passwords for one account never lock another account")
    void otherAccountUnaffected() {
        CustomerAccount omar = new AccountFixtures(accounts, hasher).account("omar@example.com");
        wrong(5);

        assertThat(login.check("omar@example.com", AccountFixtures.PASSWORD))
                .isInstanceOf(CustomerLoginService.Result.Success.class);
        assertThat(accounts.findById(omar.getId()).orElseThrow().getFailedAttempts()).isZero();
    }

    @Test
    @DisplayName("The count and the lock are kept in the account row, so a restart does not clear them")
    void storedInTheRow() {
        wrong(3);
        CustomerAccount afterThree = accounts.findByEmail("sara@example.com").orElseThrow();
        assertThat(afterThree.getFailedAttempts()).isEqualTo(3);

        wrong(2);
        CustomerAccount locked = accounts.findByEmail("sara@example.com").orElseThrow();
        assertThat(locked.getLockedUntil()).isEqualTo(TEN.plus(Duration.ofMinutes(15)));
    }

    // ---------- temporary password after a staff reset (US7, FR-052) ----------

    private void resetTo(String temporary) {
        CustomerAccount account = reload();
        account.resetPassword(hasher.hash(temporary), TEN.plus(Duration.ofHours(24)));
        accounts.saveAndFlush(account);
    }

    @Test
    @DisplayName("The temporary password logs in at 23:59 after the reset")
    void temporaryPasswordBeforeExpiry() {
        resetTo("Tmp7Kd3Np9Qa");
        clock.set(TEN.plus(Duration.ofHours(24)).minusSeconds(60));

        assertThat(login.check("sara@example.com", "Tmp7Kd3Np9Qa")).isInstanceOf(CustomerLoginService.Result.Success.class);
    }

    @Test
    @DisplayName("At 24:00 after the reset the temporary password gets \"Wrong email or password.\" and the try is counted")
    void temporaryPasswordExpired() {
        resetTo("Tmp7Kd3Np9Qa");
        clock.set(TEN.plus(Duration.ofHours(24)));

        assertThat(login.check("sara@example.com", "Tmp7Kd3Np9Qa")).isEqualTo(CustomerLoginService.Result.WRONG);
        assertThat(reload().getFailedAttempts()).isEqualTo(1);
    }
}
