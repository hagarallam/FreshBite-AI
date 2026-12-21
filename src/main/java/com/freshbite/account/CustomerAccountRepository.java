package com.freshbite.account;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** Customer accounts (F6). Emails are stored in lower case, so lookups use the lower-case value. */
public interface CustomerAccountRepository extends JpaRepository<CustomerAccount, Long> {

    Optional<CustomerAccount> findByEmail(String email);

    boolean existsByEmail(String email);

    /** Locks the row, so parallel logins count wrong passwords one by one (research.md R3). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CustomerAccount c where c.email = :email")
    Optional<CustomerAccount> findByEmailForUpdate(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CustomerAccount c where c.id = :id")
    Optional<CustomerAccount> findByIdForUpdate(@Param("id") Long id);
}
