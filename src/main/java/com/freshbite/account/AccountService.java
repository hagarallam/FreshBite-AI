package com.freshbite.account;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.common.ContactDetailsRules;
import com.freshbite.common.FormErrors;
import com.freshbite.common.UserMessages;

/**
 * A customer's own details (F6 US3, US4). Name, mobile and default address follow the checkout
 * rules and messages ({@link ContactDetailsRules}); a save is all or nothing. The email and the
 * orders already placed are never changed here (FR-025, FR-027).
 */
@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final CustomerAccountRepository accounts;

    public AccountService(CustomerAccountRepository accounts) {
        this.accounts = accounts;
    }

    /** The account's details, or empty when there is no such account. */
    @Transactional(readOnly = true)
    public Optional<AccountView> view(Long accountId) {
        return accountId == null ? Optional.empty() : accounts.findById(accountId).map(AccountView::of);
    }

    /** Checks every field; saves all three only when all are right. */
    @Transactional
    public AccountUpdateResult update(long accountId, AccountForm form) {
        FormErrors errors = new FormErrors();
        String name = ContactDetailsRules.name(form.getName());
        if (name == null) {
            errors.add("name", UserMessages.NAME_INVALID);
        }
        String mobile = ContactDetailsRules.mobile(form.getMobile());
        if (mobile == null) {
            errors.add("mobile", UserMessages.MOBILE_INVALID);
        }
        ContactDetailsRules.OptionalAddress address = ContactDetailsRules.optionalAddress(form.getDefaultAddress());
        if (!address.valid()) {
            errors.add("defaultAddress", UserMessages.ADDRESS_INVALID);
        }
        if (errors.any()) {
            return new AccountUpdateResult.Invalid(errors);
        }
        CustomerAccount account = accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new IllegalStateException("No such customer account"));
        account.updateDetails(name, mobile, address.value());
        log.info("Customer account {}: details saved", account.getId());
        return new AccountUpdateResult.Saved(AccountView.of(account));
    }
}
