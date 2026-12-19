package com.freshbite.admin;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The staff login lock (F5 FR-006, FR-006a; data-model.md "Staff login guard"; research.md R2).
 * After 5 wrong logins in a row (a wrong username or a wrong password) the staff login is locked
 * for 15 minutes; a correct login sets the count back to 0. There is one staff account, so there
 * is one guard for the whole site. It lives in memory: a restart clears it (spec Assumptions).
 */
@Service
public class StaffLoginGuard {

    private static final Logger log = LoggerFactory.getLogger(StaffLoginGuard.class);

    static final int MAX_FAILURES = 5;
    static final Duration LOCK_TIME = Duration.ofMinutes(15);

    private final Clock clock;
    private final Object lock = new Object();

    private int failures;
    private Instant lockedUntil;

    public StaffLoginGuard(Clock clock) {
        this.clock = clock;
    }

    /** True while the staff login is locked. */
    public boolean isLocked() {
        synchronized (lock) {
            endLockIfOver();
            return lockedUntil != null;
        }
    }

    /**
     * Counts one wrong login. While locked nothing is counted and the lock is not made longer.
     *
     * @return true when this wrong login started the lock (the 5th in a row)
     */
    public boolean recordFailure() {
        synchronized (lock) {
            endLockIfOver();
            if (lockedUntil != null) {
                return false;
            }
            failures++;
            if (failures < MAX_FAILURES) {
                return false;
            }
            failures = 0;
            lockedUntil = clock.instant().plus(LOCK_TIME);
            log.info("Staff login locked for 15 minutes after 5 wrong logins");
            return true;
        }
    }

    /** A correct login: the count of wrong logins starts again at 0. */
    public void recordSuccess() {
        synchronized (lock) {
            failures = 0;
        }
    }

    /** Clears the count and any lock. For tests, which share one guard per application context. */
    void reset() {
        synchronized (lock) {
            failures = 0;
            lockedUntil = null;
        }
    }

    private void endLockIfOver() {
        if (lockedUntil != null && !clock.instant().isBefore(lockedUntil)) {
            lockedUntil = null;
            failures = 0;
        }
    }
}
