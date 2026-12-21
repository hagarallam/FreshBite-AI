package com.freshbite.account;

import java.time.Instant;
import java.util.Objects;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * A customer account (F6; specs/004-customer-accounts/data-model.md "CustomerAccount"). The
 * password is kept only as a bcrypt hash (SEC-2). The wrong-password count and the lock live in the
 * row, so a restart does not clear them (FR-015). Times are stored in UTC.
 */
@Entity
@Table(name = "customer", uniqueConstraints = @UniqueConstraint(name = "uq_customer_email", columnNames = "email"))
public class CustomerAccount {

    public static final int EMAIL_MAX = 254;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    /** Stripped and lower case; never changed from the website. */
    @Column(name = "email", nullable = false, length = EMAIL_MAX, updatable = false)
    private String email;

    /** Always the international form +9715X + 7 digits (R-2). */
    @Column(name = "mobile", nullable = false, length = 13)
    private String mobile;

    /** Optional: null when the customer gave none. */
    @Column(name = "default_address", length = 300)
    private String defaultAddress;

    @Column(name = "password_hash", nullable = false, length = 60)
    private String passwordHash;

    /** Wrong passwords in a row, 0-4 (research.md R3). */
    @Column(name = "failed_attempts", nullable = false)
    private int failedAttempts;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "locked_until")
    private Instant lockedUntil;

    /** True after a staff reset, until the customer chooses a new password (FR-049). */
    @Column(name = "must_choose_new_password", nullable = false)
    private boolean mustChooseNewPassword;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "temp_password_expires_at")
    private Instant tempPasswordExpiresAt;

    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CustomerAccount() {
        // for JPA
    }

    public CustomerAccount(String name, String email, String mobile, String defaultAddress, String passwordHash,
            Instant createdAt) {
        this.name = Objects.requireNonNull(name, "name");
        this.email = Objects.requireNonNull(email, "email");
        this.mobile = Objects.requireNonNull(mobile, "mobile");
        this.defaultAddress = defaultAddress;
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    /** Name, mobile and default address from "My account" (FR-025). The email never changes. */
    public void updateDetails(String name, String mobile, String defaultAddress) {
        this.name = Objects.requireNonNull(name, "name");
        this.mobile = Objects.requireNonNull(mobile, "mobile");
        this.defaultAddress = defaultAddress;
    }

    /**
     * Saves the address checked at checkout as the default address, but only when there is none yet
     * (US5, data-model.md {@code customer.default_address}). Called inside the order transaction, so a
     * refused or rolled-back order saves nothing.
     *
     * @return whether the address was saved
     */
    public boolean setDefaultAddressIfMissing(String checkedAddress) {
        if (defaultAddress != null && !defaultAddress.isBlank()) {
            return false;
        }
        this.defaultAddress = Objects.requireNonNull(checkedAddress, "checkedAddress");
        return true;
    }

    /** True while the 15-minute lock is still running at {@code now}. */
    public boolean lockedAt(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /** A lock that has run out: the count starts again at 0 (FR-015). */
    public void clearExpiredLock(Instant now) {
        if (lockedUntil != null && !now.isBefore(lockedUntil)) {
            lockedUntil = null;
            failedAttempts = 0;
        }
    }

    /** One more wrong password; the 5th in a row locks the account until {@code lockEnd}. */
    public boolean recordFailure(int maxFailures, Instant lockEnd) {
        failedAttempts++;
        if (failedAttempts < maxFailures) {
            return false;
        }
        failedAttempts = 0;
        lockedUntil = lockEnd;
        return true;
    }

    /** A correct login: the count starts again at 0. */
    public void recordSuccess() {
        failedAttempts = 0;
    }

    /**
     * True when this account is waiting for a new password after a staff reset and the temporary
     * password has run out at {@code now} (24 hours after the reset, FR-052). The one place for this
     * rule: the login check and the session check both use it.
     */
    public boolean temporaryPasswordExpired(Instant now) {
        return mustChooseNewPassword && tempPasswordExpiresAt != null && !now.isBefore(tempPasswordExpiresAt);
    }

    /** A staff reset (FR-044, FR-045): a new temporary password, no lock, a new password needed. */
    public void resetPassword(String temporaryHash, Instant expiresAt) {
        this.passwordHash = Objects.requireNonNull(temporaryHash, "temporaryHash");
        this.mustChooseNewPassword = true;
        this.tempPasswordExpiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.failedAttempts = 0;
        this.lockedUntil = null;
    }

    /** The customer's own new password after a reset (FR-051). */
    public void chooseNewPassword(String newHash) {
        this.passwordHash = Objects.requireNonNull(newHash, "newHash");
        this.mustChooseNewPassword = false;
        this.tempPasswordExpiresAt = null;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getMobile() {
        return mobile;
    }

    public String getDefaultAddress() {
        return defaultAddress;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public boolean isMustChooseNewPassword() {
        return mustChooseNewPassword;
    }

    public Instant getTempPasswordExpiresAt() {
        return tempPasswordExpiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Only the internal number: never the email, mobile, address or hash (PRI-3, research.md R16). */
    @Override
    public String toString() {
        return "CustomerAccount[" + id + "]";
    }
}
