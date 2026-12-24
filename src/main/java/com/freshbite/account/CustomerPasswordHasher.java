package com.freshbite.account;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Customer passwords (F6, SEC-2; research.md R2). bcrypt reads at most 72 bytes, and F6 allows 64
 * characters in any alphabet (up to 256 bytes), so the password is first turned into a SHA-256
 * digest (44 ASCII characters in Base64) and that is hashed with bcrypt, cost 12. The stored value
 * is a standard bcrypt hash, and every character of the password counts.
 *
 * <p>Deliberately not a {@code PasswordEncoder} bean, so it can never replace the staff encoder.
 */
@Component
public class CustomerPasswordHasher {

    /** A real bcrypt hash of a random value nobody knows: checked for unknown emails (research.md R3). */
    public static final String DUMMY_HASH = "$2a$12$y6OYlhb2ms.G4PLrGRhuUefJb8ky5et6UvjO4H3n9rcA9vd5XnHfC";

    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);

    public String hash(String rawPassword) {
        return bcrypt.encode(digest(rawPassword));
    }

    public boolean matches(String rawPassword, String hash) {
        if (rawPassword == null || hash == null) {
            return false;
        }
        return bcrypt.matches(digest(rawPassword), hash);
    }

    private static String digest(String rawPassword) {
        try {
            byte[] sha = MessageDigest.getInstance("SHA-256").digest(rawPassword.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(sha);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available in the JDK", e);
        }
    }
}
