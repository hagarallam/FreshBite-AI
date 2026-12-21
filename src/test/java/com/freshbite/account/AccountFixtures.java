package com.freshbite.account;

import java.time.Instant;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Made-up customer accounts for the tests, saved through the repository, and a MockMvc login that
 * puts the same {@link CustomerPrincipal} into the request as a real login does.
 */
public final class AccountFixtures {

    public static final Instant CREATED = Instant.parse("2026-12-18T08:00:00Z");
    public static final String PASSWORD = "Fresh2026bite";
    public static final String NAME = "Sara Hassan";
    public static final String MOBILE = "+971501234567";
    public static final String ADDRESS = "Villa 12, Al Wasl Road, Dubai";

    private final CustomerAccountRepository accounts;
    private final CustomerPasswordHasher hasher;
    private String passwordHash;

    public AccountFixtures(CustomerAccountRepository accounts, CustomerPasswordHasher hasher) {
        this.accounts = accounts;
        this.hasher = hasher;
    }

    /** An account with the given email, password {@link #PASSWORD} and a default address. */
    public CustomerAccount account(String email) {
        return account(email, ADDRESS);
    }

    public CustomerAccount account(String email, String defaultAddress) {
        if (passwordHash == null) {
            passwordHash = hasher.hash(PASSWORD); // cost 12: hash once per fixture
        }
        return accounts.saveAndFlush(new CustomerAccount(NAME, email, MOBILE, defaultAddress, passwordHash, CREATED));
    }

    /** Logged in as this account, exactly as a real login stores it. */
    public static RequestPostProcessor customer(CustomerAccount account) {
        return customer(CustomerPrincipal.of(account));
    }

    /** Logged in with this principal, e.g. one taken before the password changed. */
    public static RequestPostProcessor customer(CustomerPrincipal principal) {
        return SecurityMockMvcRequestPostProcessors.authentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority(CustomerPrincipal.ROLE))));
    }
}
