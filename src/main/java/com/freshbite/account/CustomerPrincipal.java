package com.freshbite.account;

import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * The logged-in customer, as kept in the session (research.md R4): the account id and a stamp of
 * the password hash at login. When the hash changes (changed by hand in the database), the stamp
 * no longer matches and the session ends. The bcrypt hash itself never sits in the session.
 */
public record CustomerPrincipal(long id, String stamp) implements Serializable {

    public static final String ROLE = "ROLE_CUSTOMER";

    /** SHA-256 of the stored password hash, in hex. */
    public static String stampOf(String passwordHash) {
        try {
            byte[] sha = MessageDigest.getInstance("SHA-256").digest(passwordHash.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sha);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }

    public static CustomerPrincipal of(CustomerAccount account) {
        return new CustomerPrincipal(account.getId(), stampOf(account.getPasswordHash()));
    }

    /** The logged-in customer's account id, or null for a visitor or staff. */
    public static Long currentId() {
        Authentication login = SecurityContextHolder.getContext().getAuthentication();
        return login != null && login.getPrincipal() instanceof CustomerPrincipal principal ? principal.id() : null;
    }

    /** Only the internal number (PRI-3). */
    @Override
    public String toString() {
        return "CustomerPrincipal[" + id + "]";
    }
}
