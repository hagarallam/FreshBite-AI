package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.freshbite.common.ContactDetailsRules;
import com.freshbite.common.UserMessages;

@DisplayName("UAE mobile numbers (R-2)")
class MobileNumbersTest {

    @ParameterizedTest(name = "\"{0}\" is accepted")
    @ValueSource(strings = {"0501234567", "0521234567", "0541234567", "0551234567", "0561234567", "0581234567",
            "+971501234567", "  +971501234567  "})
    @DisplayName("05X or +9715X numbers with X in 0, 2, 4, 5, 6, 8 and 7 more digits are accepted")
    void accepted(String number) {
        assertThat(MobileNumbers.isValid(number)).isTrue();
    }

    @ParameterizedTest(name = "\"{0}\" is refused")
    @ValueSource(strings = {"0531234567", "0571234567", "050123456", "05012345678", "050 123 4567",
            "00971501234567", "971501234567", "041234567", "٠٥٠١٢٣٤٥٦٧", "+97150123456", "abc"})
    @DisplayName("Wrong prefixes, lengths, inner spaces, 00971, landlines and Arabic-Indic digits are refused")
    void refused(String number) {
        assertThat(MobileNumbers.isValid(number)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("An empty mobile number is refused")
    void empty(String number) {
        assertThat(MobileNumbers.isValid(number)).isFalse();
    }

    @Test
    @DisplayName("A wrong mobile number is refused by the shared rule, whose message is exactly the F3/F6 text")
    void exactMessage() {
        // Since C-5 the mobile is typed only at sign-up and in "My account" (their tests check the
        // message on the field); checkout takes it from the account.
        assertThat(ContactDetailsRules.mobile("0531234567")).isNull();
        assertThat(UserMessages.MOBILE_INVALID)
                .isEqualTo("Enter a UAE mobile number, e.g. 0501234567 or +971501234567.");
    }

    @Test
    @DisplayName("0501234567 is stored as +971501234567")
    void localToInternational() {
        assertThat(MobileNumbers.toInternational("0501234567")).isEqualTo("+971501234567");
        assertThat(MobileNumbers.toInternational(" 0581234567 ")).isEqualTo("+971581234567");
    }

    @Test
    @DisplayName("+971501234567 is kept as it is (without the spaces around it)")
    void internationalKept() {
        assertThat(MobileNumbers.toInternational("+971501234567")).isEqualTo("+971501234567");
        assertThat(MobileNumbers.toInternational("  +971501234567  ")).isEqualTo("+971501234567");
    }
}
