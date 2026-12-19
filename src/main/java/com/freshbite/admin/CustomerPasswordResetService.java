package com.freshbite.admin;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.account.AccountFieldRules;
import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.account.CustomerPasswordHasher;
import com.freshbite.common.UserMessages;

/**
 * Staff reset a customer's forgotten password (F5, F6 US7; research.md R13; FR-042 to FR-048).
 * The temporary password is shown to staff once and never stored or logged in plain text: only its
 * bcrypt hash is saved. The customer must choose a new password within 24 hours; the new hash also
 * ends the account's other sessions (research.md R4).
 */
@Service
public class CustomerPasswordResetService {

    static final int LENGTH = 12;
    static final Duration VALID_FOR = Duration.ofHours(24);
    /** Easy to read out on the phone: no I, l, O, o, 0 or 1. */
    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";

    private static final Logger log = LoggerFactory.getLogger(CustomerPasswordResetService.class);

    /** The one-time answer for staff. Its {@code toString} never shows the password. */
    public record TemporaryPassword(String email, String password) {

        /** "Temporary password for sara@example.com: …. Read it to the customer now. …" (FR-044). */
        public String message() {
            return UserMessages.temporaryPassword(email, password);
        }

        @Override
        public String toString() {
            return "TemporaryPassword[" + email + "]";
        }
    }

    private final CustomerAccountRepository accounts;
    private final CustomerPasswordHasher hasher;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public CustomerPasswordResetService(CustomerAccountRepository accounts, CustomerPasswordHasher hasher, Clock clock) {
        this.accounts = accounts;
        this.hasher = hasher;
        this.clock = clock;
    }

    /** The account's email for the question, when an account has this email (trimmed, any case). */
    @Transactional(readOnly = true)
    public Optional<String> find(String email) {
        return normal(email).flatMap(accounts::findByEmail).map(CustomerAccount::getEmail);
    }

    /**
     * Gives the account a new temporary password (FR-044, FR-045): the row is locked, the hash
     * replaced, a new password required within 24 hours, and the lock and the count cleared.
     * Nothing else changes. Empty when no account has this email.
     */
    @Transactional
    public Optional<TemporaryPassword> reset(String email) {
        Optional<CustomerAccount> found = normal(email).flatMap(accounts::findByEmailForUpdate);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        CustomerAccount account = found.get();
        String password = newPassword();
        account.resetPassword(hasher.hash(password), clock.instant().plus(VALID_FOR));
        log.info("Customer account {}: password reset by staff", account.getId());
        return Optional.of(new TemporaryPassword(account.getEmail(), password));
    }

    /** 12 characters from the readable alphabet, with at least one letter and one digit. */
    String newPassword() {
        while (true) {
            StringBuilder password = new StringBuilder(LENGTH);
            for (int i = 0; i < LENGTH; i++) {
                password.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            String text = password.toString();
            if (text.chars().anyMatch(Character::isLetter) && text.chars().anyMatch(Character::isDigit)) {
                return text;
            }
        }
    }

    private static Optional<String> normal(String email) {
        String normal = AccountFieldRules.normalEmail(email);
        return normal.isEmpty() || normal.length() > AccountFieldRules.EMAIL_MAX ? Optional.empty() : Optional.of(normal);
    }
}
