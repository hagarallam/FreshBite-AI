package com.freshbite.menu;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {

    /** Visible dishes only, by name A to Z. */
    List<MenuItem> findByActiveTrueOrderByNameAsc();
}
