package com.freshbite.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Money is shown in AED with 2 decimals (R-1, FR-003)")
class AedFormatTest {

    private final Locale originalLocale = Locale.getDefault();

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(originalLocale);
    }

    @Test
    @DisplayName("65 is shown as 65.00 AED")
    void wholeAmountGetsTwoDecimals() {
        assertThat(AedFormat.format(new BigDecimal("65"))).isEqualTo("65.00 AED");
    }

    @Test
    @DisplayName("1300 is shown with a comma for thousands: 1,300.00 AED")
    void thousandsGetAComma() {
        assertThat(AedFormat.format(new BigDecimal("1300"))).isEqualTo("1,300.00 AED");
    }

    @Test
    @DisplayName("10000 is shown as 10,000.00 AED")
    void tenThousand() {
        assertThat(AedFormat.format(new BigDecimal("10000.00"))).isEqualTo("10,000.00 AED");
    }

    @Test
    @DisplayName("The smallest price 0.01 is shown as 0.01 AED")
    void smallestPrice() {
        assertThat(AedFormat.format(new BigDecimal("0.01"))).isEqualTo("0.01 AED");
    }

    @Test
    @DisplayName("Zero is shown as 0.00 AED")
    void zero() {
        assertThat(AedFormat.format(BigDecimal.ZERO)).isEqualTo("0.00 AED");
    }

    @Test
    @DisplayName("The format is the same when the server's default language is Arabic (UAE)")
    void sameWithArabicDefaultLocale() {
        Locale.setDefault(Locale.forLanguageTag("ar-AE"));
        assertThat(AedFormat.format(new BigDecimal("1300"))).isEqualTo("1,300.00 AED");
    }

    @Test
    @DisplayName("The format is the same when the server's default language is German")
    void sameWithGermanDefaultLocale() {
        Locale.setDefault(Locale.GERMANY);
        assertThat(AedFormat.format(new BigDecimal("1300"))).isEqualTo("1,300.00 AED");
    }
}
