package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** Parallel wrong passwords are counted one by one (research.md R3: the account row is locked). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Ten wrong passwords at the same moment lock the account and no try is lost (F6)")
class CustomerLoginConcurrencyTest {

    @Autowired
    private CustomerLoginService login;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        clock.set(MutableClockConfig.START);
    }

    @Test
    @DisplayName("10 parallel wrong tries: 4 are answered 'wrong', the 5th locks, the other 5 meet the lock; the lock is 15 minutes")
    void parallelWrongTries() throws Exception {
        CustomerAccount sara = new AccountFixtures(accounts, hasher).account("race@example.com");
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            List<Future<CustomerLoginService.Result>> answers = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                answers.add(pool.submit(() -> {
                    start.await();
                    return login.check("race@example.com", "Wrong2026pass");
                }));
            }
            start.countDown();
            List<CustomerLoginService.Result> results = new ArrayList<>();
            for (Future<CustomerLoginService.Result> answer : answers) {
                results.add(answer.get(60, TimeUnit.SECONDS));
            }

            assertThat(results).filteredOn(CustomerLoginService.Result.WRONG::equals).hasSize(4);
            assertThat(results).filteredOn(CustomerLoginService.Result.LOCKED::equals).hasSize(6);
            CustomerAccount after = accounts.findById(sara.getId()).orElseThrow();
            assertThat(after.getLockedUntil()).isEqualTo(MutableClockConfig.START.plus(Duration.ofMinutes(15)));
            assertThat(after.getFailedAttempts()).isZero();
        } finally {
            pool.shutdownNow();
        }
    }
}
