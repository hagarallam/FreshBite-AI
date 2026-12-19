package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.CustomerSessionService.Decision;
import com.freshbite.account.CustomerSessionService.RequestKind;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** What happens to a logged-in customer's next request (research.md R4, R5). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("A customer session goes on only while the account and its password are unchanged (F6)")
class CustomerSessionServiceTest {

    @Autowired
    private CustomerSessionService sessions;

    @Autowired
    private CustomerAccountRepository accounts;

    @Autowired
    private CustomerPasswordHasher hasher;

    @Autowired
    private MutableClock clock;

    private CustomerAccount sara;

    @BeforeEach
    void setUp() {
        accounts.deleteAll();
        clock.set(MutableClockConfig.START);
        sara = new AccountFixtures(accounts, hasher).account("sara@example.com");
    }

    @Test
    @DisplayName("Same account, same password: the request goes on")
    void unchangedContinues() {
        CustomerPrincipal principal = CustomerPrincipal.of(sara);

        assertThat(sessions.decide(principal, RequestKind.PAGE)).isEqualTo(Decision.CONTINUE);
        assertThat(sessions.decide(principal, RequestKind.FETCH)).isEqualTo(Decision.CONTINUE);
    }

    @Test
    @DisplayName("The password hash changed since login (a staff reset): the session ends and the request goes on as a visitor")
    void changedPasswordEndsSession() {
        CustomerPrincipal before = CustomerPrincipal.of(sara);
        CustomerAccount account = accounts.findById(sara.getId()).orElseThrow();
        account.chooseNewPassword(hasher.hash("Other2026pass"));
        accounts.saveAndFlush(account);

        assertThat(sessions.decide(before, RequestKind.PAGE)).isEqualTo(Decision.END_AS_VISITOR);
        assertThat(sessions.decide(before, RequestKind.FETCH)).isEqualTo(Decision.END_AS_VISITOR);
    }

    @Test
    @DisplayName("The account no longer exists: the session ends and the request goes on as a visitor")
    void removedAccountEndsSession() {
        CustomerPrincipal principal = CustomerPrincipal.of(sara);
        accounts.deleteAll();

        assertThat(sessions.decide(principal, RequestKind.PAGE)).isEqualTo(Decision.END_AS_VISITOR);
    }

    @Test
    @DisplayName("A made-up stamp never continues")
    void madeUpStamp() {
        assertThat(sessions.decide(new CustomerPrincipal(sara.getId(), "0".repeat(64)), RequestKind.PAGE))
                .isEqualTo(Decision.END_AS_VISITOR);
    }
}
