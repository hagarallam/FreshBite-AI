package com.freshbite.account;

import java.time.Clock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.freshbite.common.ContactDetailsRules;
import com.freshbite.common.FormErrors;
import com.freshbite.common.UserMessages;

/**
 * Sign-up (F6 US1; data-model.md "Field rules"; research.md R8). Every field is checked on the
 * server and every wrong field is reported at once; nothing is saved unless all are right. Name,
 * mobile and address use the checkout rules and messages ({@link ContactDetailsRules}).
 */
@Service
public class SignUpService {

    private static final Logger log = LoggerFactory.getLogger(SignUpService.class);

    private final CustomerAccountRepository accounts;
    private final CustomerPasswordHasher hasher;
    private final Clock clock;

    public SignUpService(CustomerAccountRepository accounts, CustomerPasswordHasher hasher, Clock clock) {
        this.accounts = accounts;
        this.hasher = hasher;
        this.clock = clock;
    }

    public SignUpResult signUp(SignUpForm form) {
        FormErrors errors = new FormErrors();
        String name = ContactDetailsRules.name(form.getName());
        if (name == null) {
            errors.add("name", UserMessages.NAME_INVALID);
        }
        String email = AccountFieldRules.email(form.getEmail());
        if (email == null) {
            errors.add("email", UserMessages.EMAIL_INVALID);
        } else if (accounts.existsByEmail(email)) {
            errors.add("email", UserMessages.EMAIL_TAKEN);
        }
        String mobile = ContactDetailsRules.mobile(form.getMobile());
        if (mobile == null) {
            errors.add("mobile", UserMessages.MOBILE_INVALID);
        }
        if (!AccountFieldRules.passwordOk(form.getPassword())) {
            errors.add("password", UserMessages.PASSWORD_WEAK);
        }
        ContactDetailsRules.OptionalAddress address = ContactDetailsRules.optionalAddress(form.getDefaultAddress());
        if (!address.valid()) {
            errors.add("defaultAddress", UserMessages.ADDRESS_INVALID);
        }
        if (errors.any()) {
            return new SignUpResult.Invalid(errors);
        }

        CustomerAccount account = new CustomerAccount(name, email, mobile, address.value(),
                hasher.hash(form.getPassword()), clock.instant());
        try {
            account = accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            // Another sign-up with the same email won the race: the unique key refused this one.
            return new SignUpResult.Invalid(new FormErrors().add("email", UserMessages.EMAIL_TAKEN));
        }
        log.info("Customer account {} signed up", account.getId());
        return new SignUpResult.Created(account);
    }
}
