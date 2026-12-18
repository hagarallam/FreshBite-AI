package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.freshbite.common.UserMessages;

@DisplayName("Checkout details are checked on the server (F3: name, address, payment method)")
class CheckoutValidationTest {

    private static final String MOBILE = "0501234567";
    private static final String ADDRESS = "Villa 12, Al Wasl Road, Jumeirah 1, Dubai";

    private final CheckoutService service = new CheckoutService();

    private CheckoutService.Result check(String name, String mobile, String address) {
        return service.validate(new CheckoutForm(name, mobile, address, "CASH"));
    }

    @Nested
    @DisplayName("Name")
    class Name {

        @Test
        @DisplayName("A name of 2 characters and one of 80 characters are accepted")
        void lengthLimitsAccepted() {
            assertThat(check("Al", MOBILE, ADDRESS).ok()).isTrue();
            assertThat(check("M".repeat(80), MOBILE, ADDRESS).ok()).isTrue();
        }

        @Test
        @DisplayName("A name of 1 character or 81 characters is refused with the exact message")
        void lengthLimitsRefused() {
            assertThat(check("M", MOBILE, ADDRESS).errors().field("name")).isEqualTo(UserMessages.NAME_INVALID);
            assertThat(check("M".repeat(81), MOBILE, ADDRESS).errors().field("name"))
                    .isEqualTo("Enter your name (2 to 80 characters).");
        }

        @Test
        @DisplayName("Spaces around the name are removed before it is checked and stored")
        void stripped() {
            CheckoutService.Result result = check("  Mona  ", MOBILE, ADDRESS);
            assertThat(result.ok()).isTrue();
            assertThat(result.details().name()).isEqualTo("Mona");
        }

        @Test
        @DisplayName("A name of only spaces is refused with the exact message")
        void onlySpaces() {
            assertThat(check("     ", MOBILE, ADDRESS).errors().field("name")).isEqualTo(UserMessages.NAME_INVALID);
        }

        @ParameterizedTest(name = "\"{0}\" is accepted")
        @ValueSource(strings = {"Mona Ahmed", "منى أحمد", "Anne-Marie O'Neil", "Anne-Marie O’Neil", "Dr. Ali"})
        @DisplayName("Real names in English or Arabic, with hyphens, apostrophes or a dot, are accepted")
        void realNamesAccepted(String name) {
            CheckoutService.Result result = check(name, MOBILE, ADDRESS);
            assertThat(result.ok()).isTrue();
            assertThat(result.details().name()).isEqualTo(name);
        }

        @ParameterizedTest(name = "\"{0}\" is refused")
        @ValueSource(strings = {"12", "!!", "A1", "<b>Mona</b>", "A."})
        @DisplayName("Digits, symbols, markup or a single letter are refused with the exact message")
        void wrongNamesRefused(String name) {
            assertThat(check(name, MOBILE, ADDRESS).errors().field("name")).isEqualTo(UserMessages.NAME_INVALID);
        }

        @Test
        @DisplayName("80 Arabic letters count as 80 characters (accepted) and 81 are refused")
        void arabicCountedByCharacter() {
            assertThat(check("م".repeat(80), MOBILE, ADDRESS).ok()).isTrue();
            assertThat(check("م".repeat(81), MOBILE, ADDRESS).errors().field("name"))
                    .isEqualTo(UserMessages.NAME_INVALID);
        }
    }

    @Nested
    @DisplayName("Address")
    class Address {

        @Test
        @DisplayName("An address of 5 characters and one of 300 characters are accepted")
        void lengthLimitsAccepted() {
            assertThat(check("Mona", MOBILE, "Villa").ok()).isTrue();
            assertThat(check("Mona", MOBILE, "a".repeat(300)).ok()).isTrue();
        }

        @Test
        @DisplayName("An address of 4 characters or 301 characters is refused with the exact message")
        void lengthLimitsRefused() {
            assertThat(check("Mona", MOBILE, "Vill").errors().field("address"))
                    .isEqualTo("Enter your delivery address (5 to 300 characters).");
            assertThat(check("Mona", MOBILE, "a".repeat(301)).errors().field("address"))
                    .isEqualTo(UserMessages.ADDRESS_INVALID);
        }

        @Test
        @DisplayName("Spaces around the address are removed before counting, so 4 letters with spaces are refused")
        void strippedBeforeCounting() {
            assertThat(check("Mona", MOBILE, "   Vill   ").errors().field("address"))
                    .isEqualTo(UserMessages.ADDRESS_INVALID);
            CheckoutService.Result result = check("Mona", MOBILE, "  Villa 12  ");
            assertThat(result.ok()).isTrue();
            assertThat(result.details().address()).isEqualTo("Villa 12");
        }

        @Test
        @DisplayName("An address of only spaces is refused")
        void onlySpaces() {
            assertThat(check("Mona", MOBILE, "         ").errors().field("address"))
                    .isEqualTo(UserMessages.ADDRESS_INVALID);
        }
    }

    @Nested
    @DisplayName("All fields")
    class AllFields {

        @Test
        @DisplayName("Three wrong fields give the three exact messages in the order name, mobile, address")
        void allThreeWrong() {
            CheckoutErrors errors = check("1", "123", "x").errors();

            assertThat(errors.fields()).containsExactly(
                    java.util.Map.entry("name", "Enter your name (2 to 80 characters)."),
                    java.util.Map.entry("mobile", "Enter a UAE mobile number, e.g. 0501234567 or +971501234567."),
                    java.util.Map.entry("address", "Enter your delivery address (5 to 300 characters)."));
            assertThat(errors.firstField()).isEqualTo("name");
        }

        @Test
        @DisplayName("The typed values are left unchanged in the form so the page can show them again")
        void typedValuesKept() {
            CheckoutForm form = new CheckoutForm("  1  ", " 123 ", "x", "CASH");
            service.validate(form);

            assertThat(form.getName()).isEqualTo("  1  ");
            assertThat(form.getMobile()).isEqualTo(" 123 ");
            assertThat(form.getAddress()).isEqualTo("x");
        }

        @Test
        @DisplayName("Correct details are returned stripped, with the mobile in +971 form")
        void normalisedDetails() {
            CheckoutService.Result result = check(" Mona Ahmed ", " 0501234567 ", " Villa 12, Dubai ");

            assertThat(result.details()).isEqualTo(
                    new CheckoutDetails("Mona Ahmed", "+971501234567", "Villa 12, Dubai", PaymentMethod.CASH));
        }

        @ParameterizedTest(name = "payment method \"{0}\" is refused")
        @ValueSource(strings = {"BITCOIN", "cash", "", " CASH"})
        @DisplayName("A payment method other than CASH or CARD is refused as a bad request")
        void unknownPaymentMethod(String method) {
            assertThatThrownBy(() -> service.validate(new CheckoutForm("Mona", MOBILE, ADDRESS, method)))
                    .isInstanceOf(InvalidPaymentMethodException.class);
        }

        @Test
        @DisplayName("A missing payment method is refused as a bad request")
        void missingPaymentMethod() {
            assertThatThrownBy(() -> service.validate(new CheckoutForm("Mona", MOBILE, ADDRESS, null)))
                    .isInstanceOf(InvalidPaymentMethodException.class);
        }
    }
}
