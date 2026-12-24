package com.freshbite.menu;

import java.math.BigDecimal;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

/**
 * A dish FreshBite sells (table {@code menu_item}, data-model.md "MenuItem"). This feature only
 * reads dishes; staff change price, stock and visibility in F5.
 */
@Entity
@Table(name = "menu_item", indexes = @Index(name = "idx_menu_item_active", columnList = "active"))
public class MenuItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 80)
    private String name;

    @Column(name = "description", nullable = false, length = 300)
    private String description;

    /** Stored by enum name in a VARCHAR(20), also on MySQL (not a native ENUM column). */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "category", nullable = false, length = 20)
    private Category category;

    /** AED, 0.01 to 10,000.00, always 2 decimals (R-1). The same CHECK as db/mysql/schema.sql. */
    @Column(name = "price", nullable = false, precision = 7, scale = 2,
            check = @CheckConstraint(name = "chk_menu_item_price", constraint = "price >= 0.01 and price <= 10000.00"))
    private BigDecimal price;

    /** Portions left, 0 to 10,000. */
    @Column(name = "stock", nullable = false)
    private int stock;

    /** true = visible on the menu, false = hidden by staff. */
    @Column(name = "active", nullable = false)
    private boolean active;

    /**
     * How one portion is served ("per plate"), stored by name in a VARCHAR(10); PLATE when not given
     * (shown on the dish card, F1).
     */
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @ColumnDefault("'PLATE'")
    @Column(name = "portion", nullable = false, length = 10)
    private Portion portion = Portion.PLATE;

    protected MenuItem() {
        // for JPA
    }

    public MenuItem(String name, String description, Category category, BigDecimal price, int stock,
            boolean active) {
        this(name, description, category, price, stock, active, Portion.PLATE);
    }

    public MenuItem(String name, String description, Category category, BigDecimal price, int stock,
            boolean active, Portion portion) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.price = price;
        this.stock = stock;
        this.active = active;
        this.portion = portion == null ? Portion.PLATE : portion;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getStock() {
        return stock;
    }

    public boolean isActive() {
        return active;
    }

    public Portion getPortion() {
        return portion;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public void setStock(int stock) {
        this.stock = stock;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
