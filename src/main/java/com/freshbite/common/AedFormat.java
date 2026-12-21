package com.freshbite.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Objects;

/**
 * Shows an amount as AED text: 2 decimals, a comma between thousands, then " AED"
 * ({@code 65.00 AED}, {@code 1,300.00 AED}). Uses fixed English symbols so the server's default
 * language never changes the output (R-1, FR-003, research.md R6).
 */
public final class AedFormat {

    private static final DecimalFormatSymbols SYMBOLS = DecimalFormatSymbols.getInstance(Locale.ENGLISH);

    private AedFormat() {
    }

    public static String format(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount");
        // DecimalFormat is not thread-safe, so a new one is made for each call.
        DecimalFormat format = new DecimalFormat("#,##0.00", SYMBOLS);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(amount) + " AED";
    }
}
