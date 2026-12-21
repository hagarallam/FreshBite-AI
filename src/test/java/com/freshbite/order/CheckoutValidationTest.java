package com.freshbite.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.freshbite.account.CustomerAccount;
import com.freshbite.common.UserMessages;

/**
 * Checkout checks the address and payment method on the server; name and mobile come from the
 * customer's account (US5, approved C-5). The name and mobile rules themselves stay covered where
 * they are typed: ContactDetailsRulesTest, SignUpServiceTest and AccountServiceTest.
 */
@DisplayName("Checkout details are checked on the server (F3: address, payment method; name and mobile from the account)")
class CheckoutValidationTest {

    private static final String ADDRESS = "Villa 12, Al Wasl Road, Jumeirah 1, Dubai";

    private final CheckoutService service = new CheckoutService();
    private final CustomerAccount sara = new CustomerAccount("Sara Hassan", "sara@example.com", "+971501234567",
            null, "$2a$12$" + "x".repeat(53), Instant.parse("2026-12-18T08:00:00Z"));

    private CheckoutService.Result check(String address) {
        return service.validate(new CheckoutForm(address, "CASH"), sara);
    }

    @Nested
    @DisplayName("Name and mobile")
    class NameAndMobile {

        @Test
        @DisplayName("The order details take the account's name and mobile; the form has no name or mobile to check")
        void fromTheAccount() {
            CheckoutService.Result result = check(ADDRESS);

            assertThat(result.ok()).isTrue();
            assertThat(result.details().name()).isEqualTo("Sara Hassan");
            assertThat(result.details().mobile()).isEqualTo("+971501234567");
        }

        @Test
        @DisplayName("After the account's details change, the next check uses the new name and mobile")
        void currentAccountValues() {
            sara.updateDetails("Sara H. Hassan", "+971551234567", null);

            CheckoutService.Result result = check(ADDRESS);

            assertThat(result.details().name()).isEqualTo("Sara H. Hassan");
            assertThat(result.details().mobile()).isEqualTo("+971551234567");
        }

        @Test
        @DisplayName("A wrong address never reports a name or mobile error")
        void onlyAddressErrors() {
            CheckoutErrors errors = check("x").errors();

            assertThat(errors.fields()).containsOnlyKeys("address");
            assertThat(errors.firstField()).isEqualTo("address");
        }
    }

    @Nested
    @DisplayName("Address")
    class Address {

        @Test
        @DisplayName("An address of 5 characters and one of 300 characters are accepted")
        void lengthLimitsAccepted() {
            assertThat(check("Villa").ok()).isTrue();
            assertThat(check("a".repeat(300)).ok()).isTrue();
        }

        @Test
        @DisplayName("An address of 4 characters or 301 characters is refused with the exact message")
        void lengthLimitsRefused() {
            assertThat(check("Vill").errors().field("address"))
                    .isEqualTo("Enter your delivery address (5 to 300 characters).");
            assertThat(check("a".repeat(301)).errors().field("address"))
                    .isEqualTo(UserMessages.ADDRESS_INVALID);
        }

        @Test
        @DisplayName("Spaces around the address are removed before counting, so 4 letters with spaces are refused")
        void strippedBeforeCounting() {
            assertThat(check("   Vill   ").errors().field("address")).isEqualTo(UserMessages.ADDRESS_INVALID);
            CheckoutService.Result result = check("  Villa 12  ");
            assertThat(result.ok()).isTrue();
            assertThat(result.details().address()).isEqualTo("Villa 12");
        }

        @Test
        @DisplayName("An address of only spaces, an empty one and a missing one are refused")
        void blankRefused() {
            assertThat(check("         ").errors().field("address")).isEqualTo(UserMessages.ADDRESS_INVALID);
            assertThat(check("").errors().field("address")).isEqualTo(UserMessages.ADDRESS_INVALID);
            assertThat(check(null).errors().field("address")).isEqualTo(UserMessages.ADDRESS_INVALID);
        }

        @Test
        @DisplayName("The typed address is left unchanged in the form so the page can show it again")
        void typedValueKept() {
            CheckoutForm form = new CheckoutForm("  x ", "CASH");
            service.validate(form, sara);

            assertThat(form.getAddress()).isEqualTo("  x ");
        }
    }

    @Nested
    @DisplayName("All details")
    class AllDetails {

        @Test
        @DisplayName("Correct details: the account's name and mobile, the address stripped, the chosen payment method")
        void normalisedDetails() {
            CheckoutService.Result result = service.validate(new CheckoutForm(" Villa 12, Dubai ", "CARD"), sara);

            assertThat(result.details()).isEqualTo(
                    new CheckoutDetails("Sara Hassan", "+971501234567", "Villa 12, Dubai", PaymentMethod.CARD));
        }

        @ParameterizedTest(name = "payment method \"{0}\" is refused")
        @ValueSource(strings = {"BITCOIN", "cash", "", " CASH"})
        @DisplayName("A payment method other than CASH or CARD is refused as a bad request")
        void unknownPaymentMethod(String method) {
            assertThatThrownBy(() -> service.validate(new CheckoutForm(ADDRESS, method), sara))
                    .isInstanceOf(InvalidPaymentMethodException.class);
        }

        @Test
        @DisplayName("A missing payment method is refused as a bad request")
        void missingPaymentMethod() {
            assertThatThrownBy(() -> service.validate(new CheckoutForm(ADDRESS, null), sara))
                    .isInstanceOf(InvalidPaymentMethodException.class);
        }

        @Test
        @DisplayName("\"Save as my default address\" is off unless the box was ticked")
        void saveAddressDefaultsOff() {
            assertThat(new CheckoutForm().isSaveAddress()).isFalse();
            assertThat(new CheckoutForm(ADDRESS, "CASH").isSaveAddress()).isFalse();
            assertThat(new CheckoutForm(ADDRESS, "CASH", true).isSaveAddress()).isTrue();
        }
    }
}
