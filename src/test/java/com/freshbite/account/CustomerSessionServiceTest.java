package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.freshbite.account.CustomerSessionService.CustomerRequest;
import com.freshbite.account.CustomerSessionService.Decision;
import com.freshbite.account.CustomerSessionService.RequestKind;
import com.freshbite.support.MutableClock;
import com.freshbite.support.MutableClockConfig;

/** What happens to a logged-in customer's next request (research.md R4, R5). */
@SpringBootTest
@ActiveProfiles("test")
@Import(MutableClockConfig.class)
@DisplayName("A customer session goes on only while the account and its password are unchanged, and waits for a new password after a reset (F6)")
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

    private static CustomerRequest menu() {
        return new CustomerRequest(RequestKind.PAGE, "GET", "/");
    }

    private static CustomerRequest cartAdd() {
        return new CustomerRequest(RequestKind.FETCH, "POST", "/cart/add");
    }

    /** Sara after a staff reset at START, logged in with the temporary password. */
    private CustomerPrincipal resetAndLogIn() {
        CustomerAccount account = accounts.findById(sara.getId()).orElseThrow();
        account.resetPassword(hasher.hash("Tmp7Kd3Np9Qa"), MutableClockConfig.START.plus(Duration.ofHours(24)));
        return CustomerPrincipal.of(accounts.saveAndFlush(account));
    }

    @Test
    @DisplayName("Same account, same password: the request goes on")
    void unchangedContinues() {
        CustomerPrincipal principal = CustomerPrincipal.of(sara);

        assertThat(sessions.decide(principal, menu())).isEqualTo(Decision.CONTINUE);
        assertThat(sessions.decide(principal, cartAdd())).isEqualTo(Decision.CONTINUE);
    }

    @Test
    @DisplayName("The password hash changed since login (a staff reset): the session ends and the request goes on as a visitor")
    void changedPasswordEndsSession() {
        CustomerPrincipal before = CustomerPrincipal.of(sara);
        CustomerAccount account = accounts.findById(sara.getId()).orElseThrow();
        account.chooseNewPassword(hasher.hash("Other2026pass"));
        accounts.saveAndFlush(account);

        assertThat(sessions.decide(before, menu())).isEqualTo(Decision.END_AS_VISITOR);
        assertThat(sessions.decide(before, cartAdd())).isEqualTo(Decision.END_AS_VISITOR);
    }

    @Test
    @DisplayName("The account no longer exists: the session ends and the request goes on as a visitor")
    void removedAccountEndsSession() {
        CustomerPrincipal principal = CustomerPrincipal.of(sara);
        accounts.deleteAll();

        assertThat(sessions.decide(principal, menu())).isEqualTo(Decision.END_AS_VISITOR);
    }

    @Test
    @DisplayName("A made-up stamp never continues")
    void madeUpStamp() {
        assertThat(sessions.decide(new CustomerPrincipal(sara.getId(), "0".repeat(64)), menu()))
                .isEqualTo(Decision.END_AS_VISITOR);
    }

    @ParameterizedTest(name = "{0} {1} {2} must wait for the new password")
    @CsvSource({
        "PAGE, GET, /",
        "PAGE, GET, /cart",
        "PAGE, GET, /checkout",
        "PAGE, POST, /checkout",
        "PAGE, GET, /account",
        "PAGE, GET, /account/orders",
        "PAGE, GET, /account/orders/FB-0001",
        "PAGE, GET, /orders/0b7c1c3e-0000-4000-8000-000000000000",
        "FETCH, POST, /cart/add",
        "FETCH, POST, /checkout",
        "FETCH, POST, /account",
        "PAGE, GET, /logout",
        "PAGE, GET, /account/new-password-x"
    })
    @DisplayName("While a new password is needed, every other page or background request goes to Choose a new password")
    void forcedNewPassword(RequestKind kind, String method, String path) {
        CustomerPrincipal principal = resetAndLogIn();

        assertThat(sessions.decide(principal, new CustomerRequest(kind, method, path)))
                .isEqualTo(Decision.GO_TO_NEW_PASSWORD);
    }

    @ParameterizedTest(name = "{0} {1} {2} is let through")
    @CsvSource({
        "PAGE, GET, /account/new-password",
        "PAGE, POST, /account/new-password",
        "PAGE, POST, /logout",
        "PAGE, GET, /css/site.css",
        "PAGE, GET, /js/cart.js",
        "PAGE, GET, /fonts/body.woff2",
        "PAGE, GET, /images/logo-mark.svg",
        "PAGE, GET, /favicon.ico",
        "PAGE, GET, /error"
    })
    @DisplayName("While a new password is needed, the new-password page, log out, static files and the error page go on")
    void allowedWhileForced(RequestKind kind, String method, String path) {
        CustomerPrincipal principal = resetAndLogIn();

        assertThat(sessions.decide(principal, new CustomerRequest(kind, method, path))).isEqualTo(Decision.CONTINUE);
    }

    @Test
    @DisplayName("One second before 24 hours the temporary password still works; at 24 hours and after, the session has expired")
    void temporaryPasswordExpires() {
        CustomerPrincipal principal = resetAndLogIn();
        CustomerRequest page = new CustomerRequest(RequestKind.PAGE, "GET", "/account/new-password");

        clock.set(MutableClockConfig.START.plus(Duration.ofHours(24)).minusSeconds(1));
        assertThat(sessions.decide(principal, page)).isEqualTo(Decision.CONTINUE);

        clock.set(MutableClockConfig.START.plus(Duration.ofHours(24)));
        assertThat(sessions.decide(principal, page)).isEqualTo(Decision.EXPIRED);
        assertThat(sessions.decide(principal, cartAdd())).isEqualTo(Decision.EXPIRED);

        clock.set(MutableClockConfig.START.plus(Duration.ofDays(3)));
        assertThat(sessions.decide(principal, menu())).isEqualTo(Decision.EXPIRED);
    }

    @Test
    @DisplayName("A session from before the reset ends as a visitor, even while the account waits for a new password")
    void resetEndsOlderSessions() {
        CustomerPrincipal before = CustomerPrincipal.of(sara);
        resetAndLogIn();

        assertThat(sessions.decide(before, menu())).isEqualTo(Decision.END_AS_VISITOR);
        assertThat(sessions.decide(before, new CustomerRequest(RequestKind.PAGE, "GET", "/account/new-password")))
                .isEqualTo(Decision.END_AS_VISITOR);
    }
}
