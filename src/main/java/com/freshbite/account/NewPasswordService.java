package com.freshbite.account;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.common.UserMessages;

/**
 * "Choose a new password" after a staff reset (F6 US7; FR-049 to FR-052). The F6 password rule
 * applies, and the temporary password itself is refused. Saving replaces the hash, so the temporary
 * password stops working at once.
 */
@Service
public class NewPasswordService {

    private static final Logger log = LoggerFactory.getLogger(NewPasswordService.class);

    private final CustomerAccountRepository accounts;
    private final CustomerPasswordHasher hasher;
    private final Clock clock;

    public NewPasswordService(CustomerAccountRepository accounts, CustomerPasswordHasher hasher, Clock clock) {
        this.accounts = accounts;
        this.hasher = hasher;
        this.clock = clock;
    }

    /** True while this account waits for a new password after a staff reset. */
    @Transactional(readOnly = true)
    public boolean needed(long customerId) {
        return accounts.findById(customerId).map(CustomerAccount::isMustChooseNewPassword).orElse(false);
    }

    @Transactional
    public NewPasswordResult choose(long customerId, String password) {
        CustomerAccount account = accounts.findByIdForUpdate(customerId).orElse(null);
        if (account == null || !account.isMustChooseNewPassword()) {
            return NewPasswordResult.NOT_NEEDED;
        }
        Instant now = clock.instant();
        if (account.temporaryPasswordExpired(now)) {
            return NewPasswordResult.EXPIRED;
        }
        if (!AccountFieldRules.passwordOk(password)) {
            return new NewPasswordResult.Invalid(UserMessages.PASSWORD_WEAK);
        }
        if (hasher.matches(password, account.getPasswordHash())) {
            return new NewPasswordResult.Invalid(UserMessages.PASSWORD_SAME_AS_TEMPORARY);
        }
        account.chooseNewPassword(hasher.hash(password));
        log.info("Customer account {}: new password chosen", account.getId());
        return new NewPasswordResult.Saved(account);
    }
}
