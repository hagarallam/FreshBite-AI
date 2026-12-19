package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.common.UserMessages;
import com.freshbite.support.MutableClockConfig;

/** Two sign-ups with the same email at the same moment (spec US1 edge case; research.md R8). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("Two sign-ups with the same email at the same time create exactly one account (F6)")
class SignUpConcurrencyTest {

    @Autowired
    private SignUpService signUp;

    @Autowired
    private CustomerAccountRepository accounts;

    @BeforeEach
    void clear() {
        accounts.deleteAll();
    }

    private static SignUpForm form(String name) {
        SignUpForm form = new SignUpForm();
        form.setName(name);
        form.setEmail("race@example.com");
        form.setMobile("0501234567");
        form.setPassword("Fresh2026bite");
        return form;
    }

    @RepeatedTest(5)
    @DisplayName("Exactly one account is created; the other sign-up gets \"An account with this email already exists. Log in instead.\"")
    void sameEmailAtOnce() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<SignUpResult>> answers = new ArrayList<>();
            for (String name : new String[] {"Sara Hassan", "Sara Ali"}) {
                answers.add(pool.submit(() -> {
                    start.await();
                    return signUp.signUp(form(name));
                }));
            }
            start.countDown();

            List<SignUpResult> results = new ArrayList<>();
            for (Future<SignUpResult> answer : answers) {
                results.add(answer.get(30, TimeUnit.SECONDS));
            }

            assertThat(results).filteredOn(SignUpResult.Created.class::isInstance).hasSize(1);
            assertThat(results).filteredOn(SignUpResult.Invalid.class::isInstance).singleElement()
                    .extracting(r -> ((SignUpResult.Invalid) r).errors().field("email"))
                    .isEqualTo(UserMessages.EMAIL_TAKEN);
            assertThat(accounts.count()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
