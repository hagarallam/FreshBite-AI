package com.freshbite.admin;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.freshbite.support.MutableClock;

/** The 5-tries / 15-minutes staff login lock (F5 FR-006, FR-006a, SC-011; data-model.md "Staff login guard"). */
@DisplayName("Staff login lock: 5 wrong logins in a row lock the login for 15 minutes")
class StaffLoginGuardTest {

    private MutableClock clock;
    private StaffLoginGuard guard;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-18T08:00:00Z"));
        guard = new StaffLoginGuard(clock);
    }

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            guard.recordFailure();
        }
    }

    @Test
    @DisplayName("4 wrong logins leave the login open; the 5th locks it and says so")
    void fifthWrongLoginLocks() {
        fail(4);
        assertThat(guard.isLocked()).isFalse();

        assertThat(guard.recordFailure()).as("the 5th failure starts the lock").isTrue();
        assertThat(guard.isLocked()).isTrue();
    }

    @Test
    @DisplayName("The lock still holds at 14 minutes 59 seconds and is gone at exactly 15 minutes")
    void lockLastsFifteenMinutes() {
        fail(5);

        clock.advance(Duration.ofMinutes(14).plusSeconds(59));
        assertThat(guard.isLocked()).isTrue();

        clock.advance(Duration.ofSeconds(1));
        assertThat(guard.isLocked()).isFalse();
    }

    @Test
    @DisplayName("After the lock ends the count starts again at 0: 4 more wrong logins do not lock")
    void countRestartsAfterLock() {
        fail(5);
        clock.advance(Duration.ofMinutes(15));

        fail(4);
        assertThat(guard.isLocked()).isFalse();
        fail(1);
        assertThat(guard.isLocked()).isTrue();
    }

    @Test
    @DisplayName("A correct login after 3 wrong ones sets the count back to 0")
    void successResetsCount() {
        fail(3);
        guard.recordSuccess();

        fail(4);
        assertThat(guard.isLocked()).isFalse();
    }

    @Test
    @DisplayName("Wrong logins while locked do not make the lock longer")
    void failuresWhileLockedDoNotExtend() {
        fail(5);
        clock.advance(Duration.ofMinutes(10));
        assertThat(guard.recordFailure()).isFalse();

        clock.advance(Duration.ofMinutes(5));
        assertThat(guard.isLocked()).isFalse();
    }

    @Test
    @DisplayName("10 wrong logins at the same moment lock the login and no count is lost")
    void parallelFailuresAreCounted() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return guard.recordFailure();
            }));
        }
        start.countDown();
        int lockStarts = 0;
        for (Future<Boolean> result : results) {
            lockStarts += result.get(10, TimeUnit.SECONDS) ? 1 : 0;
        }
        pool.shutdown();

        assertThat(guard.isLocked()).isTrue();
        assertThat(lockStarts).as("exactly one failure starts the lock").isEqualTo(1);
    }
}
