package com.freshbite.menu;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {

    /** Visible dishes only, by name A to Z. */
    List<MenuItem> findByActiveTrueOrderByNameAsc();

    /**
     * The dishes of an order, locked until the transaction ends (SELECT ... FOR UPDATE), in id
     * order so two orders for the same dishes never wait for each other in a circle. Only one
     * customer can take the last portion (REL-1, research.md R3). Hidden dishes are included.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MenuItem m where m.id in :ids order by m.id")
    List<MenuItem> findAllByIdInForUpdate(@Param("ids") Collection<Long> ids);
}
