package com.freshbite.account;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Customer passwords are kept only as bcrypt hashes, and every character counts (SEC-2; research.md R2). */
@DisplayName("Customer passwords are stored as bcrypt hashes in which every character counts (F6)")
class CustomerPasswordHasherTest {

    private final CustomerPasswordHasher hasher = new CustomerPasswordHasher();

    @Test
    @DisplayName("The stored value is a 60-character bcrypt hash with cost 12, never the password")
    void bcryptHash() {
        String hash = hasher.hash("Fresh2026bite");

        assertThat(hash).startsWith("$2a$12$").hasSize(60);
        assertThat(hash).doesNotContain("Fresh2026bite");
        assertThat(hasher.matches("Fresh2026bite", hash)).isTrue();
        assertThat(hasher.matches("fresh2026bite", hash)).isFalse();
    }

    @Test
    @DisplayName("The same password gives a different hash each time (random salt) and both match")
    void salted() {
        String first = hasher.hash("Fresh2026bite");
        String second = hasher.hash("Fresh2026bite");

        assertThat(first).isNotEqualTo(second);
        assertThat(hasher.matches("Fresh2026bite", first)).isTrue();
        assertThat(hasher.matches("Fresh2026bite", second)).isTrue();
    }

    @Test
    @DisplayName("64 Arabic letters (128 bytes) are hashed and matched without an error")
    void longNonEnglishPassword() {
        String password = "س".repeat(63) + "1";

        String hash = hasher.hash(password);

        assertThat(hasher.matches(password, hash)).isTrue();
    }

    @Test
    @DisplayName("Two 64-character passwords that differ only in the last character do not match each other")
    void lastCharacterCounts() {
        String first = "a".repeat(62) + "1x";
        String second = "a".repeat(62) + "1y";

        String hash = hasher.hash(first);

        assertThat(hasher.matches(second, hash)).isFalse();
        assertThat(hasher.matches(first, hash)).isTrue();
    }

    @Test
    @DisplayName("The dummy hash for unknown emails is a real bcrypt hash that no normal password matches")
    void dummyHash() {
        assertThat(CustomerPasswordHasher.DUMMY_HASH).startsWith("$2a$12$").hasSize(60);
        assertThat(hasher.matches("Fresh2026bite", CustomerPasswordHasher.DUMMY_HASH)).isFalse();
    }

    @Test
    @DisplayName("A missing password or a broken hash never matches")
    void nothingMatchesBadInput() {
        assertThat(hasher.matches(null, hasher.hash("Fresh2026bite"))).isFalse();
        assertThat(hasher.matches("Fresh2026bite", null)).isFalse();
        assertThat(hasher.matches("Fresh2026bite", "not-a-hash")).isFalse();
    }
}
