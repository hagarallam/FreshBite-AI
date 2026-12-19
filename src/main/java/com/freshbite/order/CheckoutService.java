package com.freshbite.order;

import org.springframework.stereotype.Service;

import com.freshbite.common.ContactDetailsRules;
import com.freshbite.common.UserMessages;

/**
 * Checks what the visitor typed at checkout, on the server (SEC-6, FR-005 to FR-008,
 * research.md R8). The name, mobile and address rules are shared with sign-up and "My account"
 * through {@link ContactDetailsRules} (specs/004-customer-accounts/research.md R8).
 */
@Service
public class CheckoutService {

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

        String name = ContactDetailsRules.name(form.getName());
        if (name == null) {
            errors.field("name", UserMessages.NAME_INVALID);
        }
        String mobile = ContactDetailsRules.mobile(form.getMobile());
        if (mobile == null) {
            errors.field("mobile", UserMessages.MOBILE_INVALID);
        }
        String address = ContactDetailsRules.address(form.getAddress());
        if (address == null) {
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

}
