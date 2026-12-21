package com.freshbite.common;

import java.util.regex.Pattern;

import com.freshbite.order.MobileNumbers;

/**
 * The name, mobile and address rules shared by checkout (F3), sign-up and "My account" (F6), so the
 * same input always gets the same answer (002 FR-005 to FR-007; 004 research.md R8). Each method
 * returns the cleaned value to store, or {@code null} when the input is wrong. Lengths are counted
 * in characters (code points), so "منى أحمد" counts 8.
 */
public final class ContactDetailsRules {

    public static final int NAME_MIN = 2;
    public static final int NAME_MAX = 80;
    public static final int ADDRESS_MIN = 5;
    public static final int ADDRESS_MAX = 300;

    /** Letters of any alphabet (with their accents), spaces, dots, apostrophes and hyphens. */
    private static final Pattern NAME_CHARACTERS = Pattern.compile("[\\p{L}\\p{M} .'’-]+");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    /** An optional address: blank (none), a valid address, or wrong. */
    public record OptionalAddress(boolean valid, String value) {

        public boolean blank() {
            return valid && value == null;
        }
    }

    private ContactDetailsRules() {
    }

    /** The stripped name, or null: 2-80 characters, at least 2 letters, only name characters. */
    public static String name(String raw) {
        String name = strip(raw);
        int length = name.codePointCount(0, name.length());
        if (length < NAME_MIN || length > NAME_MAX || !NAME_CHARACTERS.matcher(name).matches()) {
            return null;
        }
        return LETTER.matcher(name).results().count() >= 2 ? name : null;
    }

    /** The mobile in the international form {@code +9715X…}, or null (R-2). */
    public static String mobile(String raw) {
        return MobileNumbers.isValid(raw) ? MobileNumbers.toInternational(raw) : null;
    }

    /** The stripped address, or null: 5-300 characters. */
    public static String address(String raw) {
        String address = strip(raw);
        int length = address.codePointCount(0, address.length());
        return length < ADDRESS_MIN || length > ADDRESS_MAX ? null : address;
    }

    /** A default address that may be left empty (F6): blank means "none". */
    public static OptionalAddress optionalAddress(String raw) {
        if (strip(raw).isEmpty()) {
            return new OptionalAddress(true, null);
        }
        String address = address(raw);
        return new OptionalAddress(address != null, address);
    }

    public static String strip(String raw) {
        return raw == null ? "" : raw.strip();
    }
}
