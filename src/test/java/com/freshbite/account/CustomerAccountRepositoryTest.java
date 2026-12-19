package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

/** The customer table (specs/004-customer-accounts/data-model.md "CustomerAccount"). */
@DataJpaTest
@ActiveProfiles("test")
@DisplayName("Saving and reading customer accounts (customer table, F6)")
class CustomerAccountRepositoryTest {

    private static final Instant CREATED = Instant.parse("2026-12-18T10:05:00.123456Z");
    private static final String HASH = "$2a$12$y6OYlhb2ms.G4PLrGRhuUefJb8ky5et6UvjO4H3n9rcA9vd5XnHfC";

    @Autowired
    private CustomerAccountRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    private CustomerAccount account(String email) {
        return new CustomerAccount("Sara Hassan", email, "+971501234567", "Villa 12, Al Wasl Road, Dubai", HASH,
                CREATED);
    }

    @Test
    @DisplayName("Every field of a new account is saved and read back unchanged")
    void saveAndReadEveryField() {
        CustomerAccount saved = repository.saveAndFlush(account("sara@example.com"));
        entityManager.clear();

        CustomerAccount read = repository.findById(saved.getId()).orElseThrow();

        assertThat(read.getId()).isPositive();
        assertThat(read.getName()).isEqualTo("Sara Hassan");
        assertThat(read.getEmail()).isEqualTo("sara@example.com");
        assertThat(read.getMobile()).isEqualTo("+971501234567");
        assertThat(read.getDefaultAddress()).isEqualTo("Villa 12, Al Wasl Road, Dubai");
        assertThat(read.getPasswordHash()).isEqualTo(HASH);
        assertThat(read.getFailedAttempts()).isZero();
        assertThat(read.getLockedUntil()).isNull();
        assertThat(read.isMustChooseNewPassword()).isFalse();
        assertThat(read.getTempPasswordExpiresAt()).isNull();
        assertThat(read.getCreatedAt()).isEqualTo(CREATED);
    }

    @Test
    @DisplayName("The lock, the wrong-password count and the temporary-password fields are saved too")
    void saveLockAndResetFields() {
        CustomerAccount account = account("lock@example.com");
        account.recordFailure(5, CREATED.plusSeconds(900));
        account.resetPassword(HASH, CREATED.plusSeconds(86_400));
        account.recordFailure(5, CREATED.plusSeconds(900));
        CustomerAccount saved = repository.saveAndFlush(account);
        entityManager.clear();

        CustomerAccount read = repository.findById(saved.getId()).orElseThrow();

        assertThat(read.getFailedAttempts()).isEqualTo(1);
        assertThat(read.isMustChooseNewPassword()).isTrue();
        assertThat(read.getTempPasswordExpiresAt()).isEqualTo(CREATED.plusSeconds(86_400));
    }

    @Test
    @DisplayName("An account without a default address keeps it empty (NULL)")
    void noDefaultAddress() {
        CustomerAccount saved = repository.saveAndFlush(
                new CustomerAccount("Omar Ali", "omar@example.com", "+971551234567", null, HASH, CREATED));
        entityManager.clear();

        assertThat(repository.findById(saved.getId()).orElseThrow().getDefaultAddress()).isNull();
    }

    @Test
    @DisplayName("A second account with the same email is refused by the database")
    void emailIsUnique() {
        repository.saveAndFlush(account("same@example.com"));

        assertThatThrownBy(() -> repository.saveAndFlush(account("same@example.com")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("Looking up by email finds only the exact stored (lower-case) value")
    void findByEmail() {
        repository.saveAndFlush(account("find@example.com"));

        assertThat(repository.findByEmail("find@example.com")).isPresent();
        assertThat(repository.existsByEmail("find@example.com")).isTrue();
        assertThat(repository.findByEmail("FIND@example.com")).isEmpty();
        assertThat(repository.findByEmail("other@example.com")).isEmpty();
        assertThat(repository.existsByEmail("other@example.com")).isFalse();
    }

    @Test
    @DisplayName("The locking lookups by id and by email return the account")
    void lockingLookups() {
        CustomerAccount saved = repository.saveAndFlush(account("lockrow@example.com"));
        entityManager.clear();

        assertThat(repository.findByIdForUpdate(saved.getId())).get()
                .extracting(CustomerAccount::getEmail).isEqualTo("lockrow@example.com");
        assertThat(repository.findByEmailForUpdate("lockrow@example.com")).get()
                .extracting(CustomerAccount::getId).isEqualTo(saved.getId());
        assertThat(repository.findByEmailForUpdate("nobody@example.com")).isEmpty();
    }

    @Test
    @DisplayName("An account's text form shows only its number: no email, mobile, address or hash")
    void toStringHidesPersonalData() {
        CustomerAccount saved = repository.saveAndFlush(account("private@example.com"));

        assertThat(saved.toString()).isEqualTo("CustomerAccount[" + saved.getId() + "]")
                .doesNotContain("private@example.com", "+971501234567", "Villa", HASH);
    }
}
