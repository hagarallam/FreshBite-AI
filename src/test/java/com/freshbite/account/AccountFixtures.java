package com.freshbite.account;

import java.time.Instant;
import java.util.List;

import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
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

    /** The account the service tests place orders for (every order needs one, C-4). */
    public static final String BUYER_EMAIL = "buyer@example.com";
    /** Shaped like a bcrypt hash but made by no password: nobody can log in as the buyer. */
    private static final String NO_LOGIN_HASH = "$2a$12$" + "x".repeat(53);

    /**
     * The id of the buyer account, created when it is missing. No real password is hashed, so
     * service tests stay fast; use {@link #account(String)} when a test logs in.
     */
    public static Long buyer(CustomerAccountRepository accounts) {
        return buyerAccount(accounts).getId();
    }

    /** The buyer account itself, created when it is missing. */
    public static CustomerAccount buyerAccount(CustomerAccountRepository accounts) {
        return quickAccount(accounts, BUYER_EMAIL, NAME, ADDRESS);
    }

    /**
     * An account with this email (found, or created with this name and default address) whose
     * password nobody knows; for tests that log in with {@link #logIn} rather than the login form.
     */
    public static CustomerAccount quickAccount(CustomerAccountRepository accounts, String email, String name,
            String defaultAddress) {
        return quickAccount(accounts, email, name, MOBILE, defaultAddress);
    }

    /** As {@link #quickAccount(CustomerAccountRepository, String, String, String)}, with this mobile (+971…). */
    public static CustomerAccount quickAccount(CustomerAccountRepository accounts, String email, String name,
            String mobile, String defaultAddress) {
        return accounts.findByEmail(email)
                .orElseGet(() -> accounts.saveAndFlush(
                        new CustomerAccount(name, email, mobile, defaultAddress, NO_LOGIN_HASH, CREATED)));
    }

    /**
     * A browser session logged in as the buyer, stored exactly where a real login stores it, so every
     * request made with this session is that customer (checkout needs a login since C-4).
     */
    public static MockHttpSession buyerSession(CustomerAccountRepository accounts) {
        MockHttpSession session = new MockHttpSession();
        logIn(session, buyerAccount(accounts));
        return session;
    }

    /** Puts this account's login into the session, as a real login does. */
    public static void logIn(MockHttpSession session, CustomerAccount account) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(CustomerPrincipal.of(account),
                null, List.of(new SimpleGrantedAuthority(CustomerPrincipal.ROLE))));
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);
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
