package com.freshbite.order;

import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.freshbite.common.UserMessages;

/**
 * Checks what the visitor typed at checkout, on the server (SEC-6, FR-005 to FR-008,
 * research.md R8). Lengths are counted in characters (code points), so "منى أحمد" counts 8.
 */
@Service
public class CheckoutService {

    static final int NAME_MIN = 2;
    static final int NAME_MAX = 80;
    static final int ADDRESS_MIN = 5;
    static final int ADDRESS_MAX = 300;

    /** Letters of any alphabet (with their accents), spaces, dots, apostrophes and hyphens. */
    private static final Pattern NAME_CHARACTERS = Pattern.compile("[\\p{L}\\p{M} .'’-]+");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    /** The result: the checked details, or the messages for the wrong fields. */
    public record Result(PaymentMethod paymentMethod, CheckoutDetails details, CheckoutErrors errors) {

        public boolean ok() {
            return !errors.any();
        }
    }

    /**
     * Checks every field and reports all wrong fields at once, in the order name, mobile, address.
     *
     * @throws InvalidPaymentMethodException when the payment method is not CASH or CARD
     */
    public Result validate(CheckoutForm form) {
        PaymentMethod method = paymentMethod(form.getPaymentMethod());
        CheckoutErrors errors = new CheckoutErrors();

        String name = strip(form.getName());
        if (!validName(name)) {
            errors.field("name", UserMessages.NAME_INVALID);
        }
        String mobile = null;
        if (MobileNumbers.isValid(form.getMobile())) {
            mobile = MobileNumbers.toInternational(form.getMobile());
        } else {
            errors.field("mobile", UserMessages.MOBILE_INVALID);
        }
        String address = strip(form.getAddress());
        int addressLength = address.codePointCount(0, address.length());
        if (addressLength < ADDRESS_MIN || addressLength > ADDRESS_MAX) {
            errors.field("address", UserMessages.ADDRESS_INVALID);
        }

        CheckoutDetails details = errors.any() ? null : new CheckoutDetails(name, mobile, address, method);
        return new Result(method, details, errors);
    }

    /** Only "CASH" and "CARD" are accepted (FR-008). */
    static PaymentMethod paymentMethod(String raw) {
        if (PaymentMethod.CASH.name().equals(raw)) {
            return PaymentMethod.CASH;
        }
        if (PaymentMethod.CARD.name().equals(raw)) {
            return PaymentMethod.CARD;
        }
        throw new InvalidPaymentMethodException();
    }

    private static boolean validName(String name) {
        int length = name.codePointCount(0, name.length());
        if (length < NAME_MIN || length > NAME_MAX || !NAME_CHARACTERS.matcher(name).matches()) {
            return false;
        }
        return LETTER.matcher(name).results().count() >= 2;
    }

    private static String strip(String raw) {
        return raw == null ? "" : raw.strip();
    }
}
