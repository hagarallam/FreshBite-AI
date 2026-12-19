package com.freshbite.account;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The customer login check (F6 US2; research.md R3). Every rule lives here; the Spring Security
 * provider only adapts the answer. The account row is locked for the whole check, so parallel wrong
 * tries are counted one by one.
 *
 * <ol>
 * <li>Unknown email: one bcrypt check against a dummy hash (same time as a real check) → Wrong.</li>
 * <li>Locked: Locked; the try is not counted and the lock is not made longer.</li>
 * <li>A lock that has run out is cleared and the count starts again at 0.</li>
 * <li>Right password (and not an expired temporary one) → count 0 → Success.</li>
 * <li>Otherwise the try is counted; the 5th in a row locks for 15 minutes → Locked; else Wrong.</li>
 * </ol>
 */
@Service
public class CustomerLoginService {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK_TIME = Duration.ofMinutes(15);

    private static final Logger log = LoggerFactory.getLogger(CustomerLoginService.class);

    /** The answer to one login try. */
    public sealed interface Result permits Result.Success, Result.Refused {

        Result WRONG = Refused.WRONG;
        Result LOCKED = Refused.LOCKED;

        record Success(CustomerAccount account) implements Result {
        }

        enum Refused implements Result {
            WRONG, LOCKED
        }
    }

    private final CustomerAccountRepository accounts;
    private final CustomerPasswordHasher hasher;
    private final Clock clock;

    public CustomerLoginService(CustomerAccountRepository accounts, CustomerPasswordHasher hasher, Clock clock) {
        this.accounts = accounts;
        this.hasher = hasher;
        this.clock = clock;
    }

    @Transactional
    public Result check(String email, String password) {
        String normal = AccountFieldRules.normalEmail(email);
        Optional<CustomerAccount> found = normal.isEmpty() ? Optional.empty() : accounts.findByEmailForUpdate(normal);
        if (found.isEmpty()) {
            hasher.matches(password == null ? "" : password, CustomerPasswordHasher.DUMMY_HASH);
            return Result.WRONG;
        }
        CustomerAccount account = found.get();
        Instant now = clock.instant();
        if (account.lockedAt(now)) {
            log.info("Customer account {}: login refused, account locked", account.getId());
            return Result.LOCKED;
        }
        account.clearExpiredLock(now);
        if (hasher.matches(password, account.getPasswordHash()) && !account.temporaryPasswordExpired(now)) {
            account.recordSuccess();
            log.info("Customer account {}: login ok", account.getId());
            return new Result.Success(account);
        }
        if (account.recordFailure(MAX_FAILURES, now.plus(LOCK_TIME))) {
            log.info("Customer account {}: locked for 15 minutes after 5 wrong passwords", account.getId());
            return Result.LOCKED;
        }
        log.info("Customer account {}: login wrong", account.getId());
        return Result.WRONG;
    }
}
