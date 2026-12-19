package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** Choosing a new password after a staff reset (F6 US7; plan.md test plan "New password"). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Choose a new password: the F6 rule, never the temporary one, and the temporary one stops working")
class NewPasswordServiceTest {

    static final String TEMPORARY = "Tmp7Kd3Np9Qa";
    private static final Instant TEN = Instant.parse("2026-12-18T10:00:00Z");

    @Autowired
    private NewPasswordService newPasswords;

    @Autowired
    private CustomerLoginService login;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MutableClock clock;

    private CustomerAccount sara;

    @AfterEach
    void resetClock() {
        clock.set(MutableClockConfig.START); // the clock is shared with other test classes
    }

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        clock.set(TEN);
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
        CustomerAccount account = reload();
        account.resetPassword(hasher.hash(TEMPORARY), TEN.plus(Duration.ofHours(24)));
        accounts.saveAndFlush(account);
    }

    private CustomerAccount reload() {
        return accounts.findById(sara.getId()).orElseThrow();
    }

    @Test
    @DisplayName("A new password is needed only after a reset")
    void needed() {
        assertThat(newPasswords.needed(sara.getId())).isTrue();

        newPasswords.choose(sara.getId(), "Brand2026new");

        assertThat(newPasswords.needed(sara.getId())).isFalse();
    }

    @Test
    @DisplayName("A valid new password replaces the hash, ends the 'new password needed' state and clears the expiry")
    void saved() {
        NewPasswordResult result = newPasswords.choose(sara.getId(), "Brand2026new");

        assertThat(result).isInstanceOf(NewPasswordResult.Saved.class);
        CustomerAccount after = reload();
        assertThat(hasher.matches("Brand2026new", after.getPasswordHash())).isTrue();
        assertThat(after.isMustChooseNewPassword()).isFalse();
        assertThat(after.getTempPasswordExpiresAt()).isNull();
    }

    @Test
    @DisplayName("After saving, the temporary password no longer logs in and the new one does")
    void temporaryStopsWorking() {
        newPasswords.choose(sara.getId(), "Brand2026new");

        assertThat(login.check("sara@example.com", TEMPORARY)).isEqualTo(CustomerLoginService.Result.WRONG);
        assertThat(login.check("sara@example.com", "Brand2026new")).isInstanceOf(CustomerLoginService.Result.Success.class);
    }

    @ParameterizedTest(name = "\"{0}\" is too weak")
    @NullAndEmptySource
    @ValueSource(strings = {"short1", "onlyletters", "1234567890", "a1a1a1a1a"})
    @DisplayName("A password that breaks the F6 rule gets the F6 message and changes nothing")
    void weak(String password) {
        String hash = reload().getPasswordHash();

        NewPasswordResult result = newPasswords.choose(sara.getId(), password);

        assertThat(result).isEqualTo(new NewPasswordResult.Invalid(UserMessages.PASSWORD_WEAK));
        assertThat(reload().getPasswordHash()).isEqualTo(hash);
        assertThat(reload().isMustChooseNewPassword()).isTrue();
    }

    @Test
    @DisplayName("The temporary password itself is refused with \"Choose a password different from the temporary one.\"")
    void sameAsTemporary() {
        NewPasswordResult result = newPasswords.choose(sara.getId(), TEMPORARY);

        assertThat(result).isEqualTo(new NewPasswordResult.Invalid(UserMessages.PASSWORD_SAME_AS_TEMPORARY));
        assertThat(UserMessages.PASSWORD_SAME_AS_TEMPORARY).isEqualTo("Choose a password different from the temporary one.");
        assertThat(reload().isMustChooseNewPassword()).isTrue();
    }

    @Test
    @DisplayName("When no new password is needed, nothing is changed")
    void notNeeded() {
        newPasswords.choose(sara.getId(), "Brand2026new");
        String hash = reload().getPasswordHash();

        assertThat(newPasswords.choose(sara.getId(), "Other2026pass")).isEqualTo(NewPasswordResult.NOT_NEEDED);
        assertThat(reload().getPasswordHash()).isEqualTo(hash);
    }

    @Test
    @DisplayName("At 24 hours after the reset the temporary password has run out and nothing can be saved")
    void expired() {
        clock.set(TEN.plus(Duration.ofHours(24)));

        assertThat(newPasswords.choose(sara.getId(), "Brand2026new")).isEqualTo(NewPasswordResult.EXPIRED);
        assertThat(reload().isMustChooseNewPassword()).isTrue();
    }
}
