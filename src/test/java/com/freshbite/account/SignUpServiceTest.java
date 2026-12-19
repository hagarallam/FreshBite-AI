package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** Sign-up rules (F6; spec US1; data-model.md "Field rules"; research.md R8). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Sign-up checks every field on the server and stores only a bcrypt hash of the password (F6)")
class SignUpServiceTest {

    @Autowired
    private SignUpService signUp;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void clear() {
        accounts.deleteAll();
        clock.set(MutableClockConfig.START); // the clock is shared: never rely on another test leaving it here
    }

    /** The F6 example: Sara, a Dubai mobile, a strong password and a default address. */
    private static SignUpForm example() {
        SignUpForm form = new SignUpForm();
        form.setName("Sara Hassan");
        form.setEmail("sara@example.com");
        form.setMobile("0501234567");
        form.setPassword("Fresh2026bite");
        form.setDefaultAddress("Villa 12, Al Wasl Road, Dubai");
        return form;
    }

    private CustomerAccount created(SignUpForm form) {
        SignUpResult result = signUp.signUp(form);
        assertThat(result).isInstanceOf(SignUpResult.Created.class);
        return accounts.findById(((SignUpResult.Created) result).account().getId()).orElseThrow();
    }

    private Map<String, String> errors(SignUpForm form) {
        SignUpResult result = signUp.signUp(form);
        assertThat(result).isInstanceOf(SignUpResult.Invalid.class);
        return ((SignUpResult.Invalid) result).errors().fields();
    }

    @Nested
    @DisplayName("A correct sign-up")
    class Accepted {

        @Test
        @DisplayName("The F6 example creates one account with every value stored as cleaned up")
        void f6Example() {
            CustomerAccount account = created(example());

            assertThat(account.getName()).isEqualTo("Sara Hassan");
            assertThat(account.getEmail()).isEqualTo("sara@example.com");
            assertThat(account.getMobile()).isEqualTo("+971501234567");
            assertThat(account.getDefaultAddress()).isEqualTo("Villa 12, Al Wasl Road, Dubai");
            assertThat(account.getFailedAttempts()).isZero();
            assertThat(account.getLockedUntil()).isNull();
            assertThat(account.isMustChooseNewPassword()).isFalse();
            assertThat(account.getCreatedAt()).isEqualTo(MutableClockConfig.START);
            assertThat(accounts.count()).isEqualTo(1);
        }

        @Test
        @DisplayName("The email is stored stripped and in lower case")
        void emailLowerCase() {
            SignUpForm form = example();
            form.setEmail("  Sara.Hassan@Example.COM ");

            assertThat(created(form).getEmail()).isEqualTo("sara.hassan@example.com");
        }

        @Test
        @DisplayName("The stored password is a 60-character bcrypt hash (cost 12), never the password itself")
        void hashStored() {
            CustomerAccount account = created(example());

            assertThat(account.getPasswordHash()).startsWith("$2a$12$").hasSize(60).doesNotContain("Fresh2026bite");
            assertThat(hasher.matches("Fresh2026bite", account.getPasswordHash())).isTrue();
        }

        @Test
        @DisplayName("A blank default address is stored as none")
        void blankAddressIsNone() {
            SignUpForm form = example();
            form.setDefaultAddress("   ");

            assertThat(created(form).getDefaultAddress()).isNull();
        }

        @Test
        @DisplayName("A missing default address is stored as none")
        void missingAddressIsNone() {
            SignUpForm form = example();
            form.setDefaultAddress(null);

            assertThat(created(form).getDefaultAddress()).isNull();
        }

        @Test
        @DisplayName("A password of exactly 10 characters is accepted")
        void password10() {
            SignUpForm form = example();
            form.setPassword("fresh2026b");

            assertThat(hasher.matches("fresh2026b", created(form).getPasswordHash())).isTrue();
        }

        @Test
        @DisplayName("A password of exactly 64 characters is accepted")
        void password64() {
            SignUpForm form = example();
            String password = "a".repeat(63) + "1";
            form.setPassword(password);

            assertThat(hasher.matches(password, created(form).getPasswordHash())).isTrue();
        }

        @Test
        @DisplayName("Letters of any alphabet count: 'سارة٢٠٢٦abc1' is accepted")
        void arabicLettersCount() {
            SignUpForm form = example();
            form.setPassword("سارة٢٠٢٦abc1");

            assertThat(hasher.matches("سارة٢٠٢٦abc1", created(form).getPasswordHash())).isTrue();
        }

        @Test
        @DisplayName("Spaces in the password are kept exactly as typed")
        void spacesKept() {
            SignUpForm form = example();
            form.setPassword(" Fresh 2026 bite ");

            String hash = created(form).getPasswordHash();

            assertThat(hasher.matches(" Fresh 2026 bite ", hash)).isTrue();
            assertThat(hasher.matches("Fresh 2026 bite", hash)).isFalse();
        }

        @Test
        @DisplayName("An email of exactly 254 characters is accepted")
        void email254() {
            SignUpForm form = example();
            String email = "a".repeat(254 - "@example.com".length()) + "@example.com";
            form.setEmail(email);

            assertThat(created(form).getEmail()).hasSize(254);
        }
    }

    @Nested
    @DisplayName("The email")
    class Email {

        @ParameterizedTest(name = "\"{0}\" is refused")
        @ValueSource(strings = {"sara@", "sara.example.com", "", "   ", "sa ra@example.com", "sara@exa mple.com",
                "@example.com", "sara@example", "sara@@example.com", "sara\u0007@example.com"})
        @DisplayName("A wrong email gets \"Enter a valid email address.\"")
        void invalid(String email) {
            SignUpForm form = example();
            form.setEmail(email);

            assertThat(errors(form)).containsEntry("email", UserMessages.EMAIL_INVALID);
            assertThat(accounts.count()).isZero();
        }

        @Test
        @DisplayName("An email of 255 characters gets \"Enter a valid email address.\"")
        void tooLong() {
            SignUpForm form = example();
            form.setEmail("a".repeat(255 - "@example.com".length()) + "@example.com");

            assertThat(errors(form)).containsEntry("email", UserMessages.EMAIL_INVALID);
        }

        @Test
        @DisplayName("A missing email gets \"Enter a valid email address.\"")
        void missing() {
            SignUpForm form = example();
            form.setEmail(null);

            assertThat(errors(form)).containsEntry("email", UserMessages.EMAIL_INVALID);
        }

        @Test
        @DisplayName("An email already used, in any mix of upper and lower case, gets \"An account with this email already exists. Log in instead.\"")
        void alreadyUsed() {
            created(example());
            SignUpForm again = example();
            again.setEmail(" SARA@Example.com");

            assertThat(errors(again)).containsEntry("email", UserMessages.EMAIL_TAKEN);
            assertThat(accounts.count()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("The password")
    class Password {

        @ParameterizedTest(name = "\"{0}\" is refused")
        @ValueSource(strings = {"fresh2026", "freshbitekitchen", "2026202620", "سارة٢٠٢٦abcd", "          ",
                "١٢٣٤٥٦٧٨٩٠abc"})
        @DisplayName("Too short, no letter or no digit 0-9 gets \"Use 10 to 64 characters with at least one letter and one number.\"")
        void weak(String password) {
            SignUpForm form = example();
            form.setPassword(password);

            assertThat(errors(form)).containsEntry("password", UserMessages.PASSWORD_WEAK);
            assertThat(accounts.count()).isZero();
        }

        @Test
        @DisplayName("A password of 65 characters is refused")
        void tooLong() {
            SignUpForm form = example();
            form.setPassword("a".repeat(64) + "1");

            assertThat(errors(form)).containsEntry("password", UserMessages.PASSWORD_WEAK);
        }

        @Test
        @DisplayName("A missing password is refused")
        void missing() {
            SignUpForm form = example();
            form.setPassword(null);

            assertThat(errors(form)).containsEntry("password", UserMessages.PASSWORD_WEAK);
        }

        @Test
        @DisplayName("Lengths count characters, not bytes: 64 Arabic letters plus nothing else is still refused (no digit), 63 + '1' is accepted")
        void countsCharacters() {
            SignUpForm noDigit = example();
            noDigit.setPassword("س".repeat(64));
            assertThat(errors(noDigit)).containsEntry("password", UserMessages.PASSWORD_WEAK);

            SignUpForm ok = example();
            ok.setPassword("س".repeat(63) + "1");
            assertThat(created(ok).getPasswordHash()).startsWith("$2a$12$");
        }
    }

    @Nested
    @DisplayName("Name, mobile and default address use the checkout rules and messages")
    class ContactDetails {

        @ParameterizedTest(name = "name \"{0}\" is refused")
        @ValueSource(strings = {"", "S", "Sara 2", "<b>Sara</b>"})
        @DisplayName("A wrong name gets \"Enter your name (2 to 80 characters).\"")
        void name(String name) {
            SignUpForm form = example();
            form.setName(name);

            assertThat(errors(form)).containsEntry("name", UserMessages.NAME_INVALID);
        }

        @ParameterizedTest(name = "mobile \"{0}\" is refused")
        @ValueSource(strings = {"", "0511234567", "050123456", "+971501234567890", "0501234567x", "050 123 4567"})
        @DisplayName("A wrong mobile gets \"Enter a UAE mobile number, e.g. 0501234567 or +971501234567.\"")
        void mobile(String mobile) {
            SignUpForm form = example();
            form.setMobile(mobile);

            assertThat(errors(form)).containsEntry("mobile", UserMessages.MOBILE_INVALID);
        }

        @Test
        @DisplayName("Spaces before and after the mobile are removed and it is stored as +9715X")
        void mobileWithSpaces() {
            SignUpForm form = example();
            form.setMobile("  0551234567 ");

            assertThat(created(form).getMobile()).isEqualTo("+971551234567");
        }

        @Test
        @DisplayName("A default address of 1 to 4 characters gets \"Enter your delivery address (5 to 300 characters).\"")
        void addressTooShort() {
            SignUpForm form = example();
            form.setDefaultAddress("Villa");
            assertThat(created(form).getDefaultAddress()).isEqualTo("Villa");

            accounts.deleteAll();
            SignUpForm tooShort = example();
            tooShort.setDefaultAddress("Vila");
            assertThat(errors(tooShort)).containsEntry("defaultAddress", UserMessages.ADDRESS_INVALID);
        }

        @Test
        @DisplayName("A default address of 301 characters is refused")
        void addressTooLong() {
            SignUpForm form = example();
            form.setDefaultAddress("a".repeat(301));

            assertThat(errors(form)).containsEntry("defaultAddress", UserMessages.ADDRESS_INVALID);
        }
    }

    @Test
    @DisplayName("Several wrong fields at once: every error is shown, in form order, and nothing is saved")
    void everyErrorAtOnce() {
        SignUpForm form = new SignUpForm();
        form.setName("S");
        form.setEmail("sara@");
        form.setMobile("123");
        form.setPassword("short1");
        form.setDefaultAddress("Vila");

        Map<String, String> errors = errors(form);

        assertThat(errors.keySet()).containsExactly("name", "email", "mobile", "password", "defaultAddress");
        assertThat(errors.values()).containsExactly(UserMessages.NAME_INVALID, UserMessages.EMAIL_INVALID,
                UserMessages.MOBILE_INVALID, UserMessages.PASSWORD_WEAK, UserMessages.ADDRESS_INVALID);
        assertThat(accounts.count()).isZero();
    }

    @Test
    @DisplayName("Two passwords that differ only in the 64th character give different accounts' hashes that do not cross-match")
    void lastCharacterCounts() {
        SignUpForm first = example();
        first.setPassword("a".repeat(62) + "1x");
        String hash = created(first).getPasswordHash();

        assertThat(hasher.matches("a".repeat(62) + "1y", hash)).isFalse();
    }
}
