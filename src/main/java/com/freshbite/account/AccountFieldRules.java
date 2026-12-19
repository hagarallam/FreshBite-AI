package com.freshbite.account;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The email and password rules of F6 (data-model.md "Field rules"; research.md R8), shared by
 * sign-up, login, "Choose a new password" and the staff reset lookup.
 */
public final class AccountFieldRules {

    public static final int EMAIL_MAX = CustomerAccount.EMAIL_MAX;
    public static final int PASSWORD_MIN = 10;
    public static final int PASSWORD_MAX = 64;

    /** One {@code @}, something before it, a dot after it, no spaces. */
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern CONTROL = Pattern.compile("\\p{Cntrl}");

    private AccountFieldRules() {
    }

    /** The email as stored (stripped, lower case), whether or not it is valid. */
    public static String normalEmail(String raw) {
        return raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT);
    }

    /** The stored form of a valid email, or null: 1-254 characters, one {@code @}, a dot after it. */
    public static String email(String raw) {
        String email = normalEmail(raw);
        if (email.isEmpty() || email.length() > EMAIL_MAX || CONTROL.matcher(email).find()
                || !EMAIL.matcher(email).matches()) {
            return null;
        }
        return email;
    }

    /**
     * True when the password, exactly as typed (never stripped), has 10-64 characters (code points),
     * at least one letter of any alphabet and at least one digit 0-9.
     */
    public static boolean passwordOk(String raw) {
        if (raw == null) {
            return false;
        }
        int length = raw.codePointCount(0, raw.length());
        if (length < PASSWORD_MIN || length > PASSWORD_MAX) {
            return false;
        }
        boolean letter = raw.codePoints().anyMatch(Character::isLetter);
        boolean digit = raw.codePoints().anyMatch(c -> c >= '0' && c <= '9');
        return letter && digit;
    }
}
