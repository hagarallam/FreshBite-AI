package com.freshbite.order;

import org.springframework.stereotype.Service;

import com.freshbite.account.CustomerAccount;
import com.freshbite.common.ContactDetailsRules;
import com.freshbite.common.UserMessages;

/**
 * Checks what the customer typed at checkout, on the server (SEC-6, FR-005 to FR-008,
 * research.md R8): the address, with the rule shared with sign-up and "My account" through
 * {@link ContactDetailsRules}, and the payment method. Name and mobile are not typed at checkout
 * any more: they come from the customer's account (C-5, specs/006-menu-search-and-login-checkout
 * research.md R4), where they were checked when saved.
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
     * Checks the address and payment method and, when they are right, builds the details to store:
     * the account's current name and mobile, the address without spaces around it, the method.
     *
     * @param account the customer placing the order, as loaded in the order transaction
     * @throws InvalidPaymentMethodException when the payment method is not CASH or CARD
     */
    public Result validate(CheckoutForm form, CustomerAccount account) {
        PaymentMethod method = paymentMethod(form.getPaymentMethod());
        CheckoutErrors errors = new CheckoutErrors();

        String address = ContactDetailsRules.address(form.getAddress());
        if (address == null) {
            errors.field("address", UserMessages.ADDRESS_INVALID);
        }

        CheckoutDetails details = errors.any() ? null
                : new CheckoutDetails(account.getName(), account.getMobile(), address, method);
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
