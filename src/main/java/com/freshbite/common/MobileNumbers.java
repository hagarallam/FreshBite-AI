package com.freshbite.common;

import java.util.regex.Pattern;

/**
 * UAE mobile numbers (R-2, FR-006): {@code 05} + one of 0 2 4 5 6 8 + 7 digits, or the same with
 * {@code +971} instead of the first 0. Spaces before and after are removed; nothing else is
 * forgiven (no inner spaces, no 00971, no Arabic-Indic digits).
 */
public final class MobileNumbers {

    /** [0-9] is ASCII only, unlike \d with Unicode flags. */
    private static final Pattern UAE_MOBILE = Pattern.compile("(?:05|\\+9715)[024568][0-9]{7}");

    private MobileNumbers() {
    }

    public static boolean isValid(String raw) {
        return raw != null && UAE_MOBILE.matcher(raw.strip()).matches();
    }

    /** "0501234567" → "+971501234567"; "+971501234567" stays as it is. Only for valid numbers. */
    public static String toInternational(String raw) {
        if (!isValid(raw)) {
            throw new IllegalArgumentException("Not a UAE mobile number");
        }
        String number = raw.strip();
        return number.startsWith("0") ? "+971" + number.substring(1) : number;
    }
}
