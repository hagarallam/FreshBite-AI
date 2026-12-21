package com.freshbite.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.freshbite.account.CustomerAccount;
import com.freshbite.order.CheckoutForm;
import com.freshbite.order.CheckoutService;

/**
 * The shared name, mobile and address rules (002 FR-005 to FR-007; 004 research.md R8). Sign-up,
 * "My account" and checkout all use these, so they give the same answer for the same input.
 */
@DisplayName("Name, mobile and address are checked the same way everywhere (F3, F6)")
class ContactDetailsRulesTest {

    @Nested
    @DisplayName("Name")
    class Name {

        @ParameterizedTest(name = "\"{0}\" is accepted")
        @ValueSource(strings = {"Al", "Sara Hassan", "منى أحمد", "Anne-Marie O'Neil", "Anne-Marie O’Neil", "Dr. Ali"})
        @DisplayName("Real names in any alphabet, with hyphens, apostrophes or a dot, are accepted")
        void accepted(String name) {
            assertThat(ContactDetailsRules.name(name)).isEqualTo(name);
        }

        @Test
        @DisplayName("80 characters are accepted; spaces around the name are removed")
        void limitsAndStrip() {
            assertThat(ContactDetailsRules.name("M".repeat(80))).isEqualTo("M".repeat(80));
            assertThat(ContactDetailsRules.name("م".repeat(80))).isEqualTo("م".repeat(80));
            assertThat(ContactDetailsRules.name("  Sara  ")).isEqualTo("Sara");
        }

        @ParameterizedTest(name = "\"{0}\" is refused")
        @ValueSource(strings = {"", "   ", "M", "12", "!!", "A1", "<b>Mona</b>", "A."})
        @DisplayName("Too short, digits, symbols, markup or a single letter are refused")
        void refused(String name) {
            assertThat(ContactDetailsRules.name(name)).isNull();
        }

        @Test
        @DisplayName("81 characters and a missing name are refused")
        void tooLongOrMissing() {
            assertThat(ContactDetailsRules.name("M".repeat(81))).isNull();
            assertThat(ContactDetailsRules.name(null)).isNull();
        }
    }

    @Nested
    @DisplayName("Mobile")
    class Mobile {

        @Test
        @DisplayName("A local UAE mobile is saved in the international form; spaces around it are removed")
        void international() {
            assertThat(ContactDetailsRules.mobile(" 0551234567 ")).isEqualTo("+971551234567");
            assertThat(ContactDetailsRules.mobile("+971501234567")).isEqualTo("+971501234567");
        }

        @ParameterizedTest(name = "\"{0}\" is refused")
        @ValueSource(strings = {"", "0511234567", "050123456", "05012345678", "050 123 4567", "00971501234567",
                "٠٥٠١٢٣٤٥٦٧"})
        @DisplayName("Numbers that are not UAE mobiles are refused")
        void refused(String mobile) {
            assertThat(ContactDetailsRules.mobile(mobile)).isNull();
        }
    }

    @Nested
    @DisplayName("Address")
    class Address {

        @Test
        @DisplayName("5 and 300 characters are accepted, after removing spaces around the address")
        void limits() {
            assertThat(ContactDetailsRules.address("  Villa ")).isEqualTo("Villa");
            assertThat(ContactDetailsRules.address("a".repeat(300))).isEqualTo("a".repeat(300));
        }

        @Test
        @DisplayName("4 and 301 characters, empty and missing are refused")
        void refused() {
            assertThat(ContactDetailsRules.address("Vill")).isNull();
            assertThat(ContactDetailsRules.address("a".repeat(301))).isNull();
            assertThat(ContactDetailsRules.address("   ")).isNull();
            assertThat(ContactDetailsRules.address(null)).isNull();
        }

        @Test
        @DisplayName("The optional default address: blank means none, anything else follows the address rule")
        void optional() {
            assertThat(ContactDetailsRules.optionalAddress("   ").blank()).isTrue();
            assertThat(ContactDetailsRules.optionalAddress(null).blank()).isTrue();
            assertThat(ContactDetailsRules.optionalAddress("Villa 4, Al Barsha 1").value()).isEqualTo("Villa 4, Al Barsha 1");
            assertThat(ContactDetailsRules.optionalAddress("Vill").valid()).isFalse();
        }
    }

    @Test
    @DisplayName("Checkout gives the same address message as these rules for the same wrong input (name and mobile come from the account, C-5)")
    void checkoutUsesTheSameRules() {
        CustomerAccount account = new CustomerAccount("Sara Hassan", "sara@example.com", "+971501234567", null,
                "$2a$12$" + "x".repeat(53), Instant.parse("2026-12-18T08:00:00Z"));
        CheckoutService.Result result = new CheckoutService().validate(new CheckoutForm("Vill", "CASH"), account);

        assertThat(ContactDetailsRules.address("Vill")).isNull();
        assertThat(result.errors().field("address")).isEqualTo(UserMessages.ADDRESS_INVALID);
    }
}
