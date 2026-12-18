package com.freshbite.order;

import java.math.BigDecimal;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One dish in an order (table {@code order_line}, data-model.md "Entity: OrderLine"). The dish
 * name and unit price are copies made when the order was placed (R-5), so later menu changes never
 * change the order.
 *
 * <p>{@code menuItemId} is a plain column here; the MySQL schema adds the foreign key to
 * {@code menu_item} (db/mysql/schema.sql). Dishes are hidden, never deleted, in version 1.
 */
@Entity
@Table(name = "order_line")
public class OrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private CustomerOrder order;

    @Column(name = "menu_item_id", nullable = false)
    private long menuItemId;

    @Column(name = "item_name", nullable = false, length = 80)
    private String itemName;

    @Column(name = "unit_price", nullable = false, precision = 7, scale = 2)
    private BigDecimal unitPrice;

    /** 1 to 20 (F2). */
    @Column(name = "quantity", nullable = false)
    private int quantity;

    protected OrderLine() {
        // for JPA
    }

    OrderLine(CustomerOrder order, long menuItemId, String itemName, BigDecimal unitPrice, int quantity) {
        if (quantity < 1 || quantity > 20) {
            throw new IllegalArgumentException("quantity must be 1 to 20");
        }
        this.order = Objects.requireNonNull(order, "order");
        this.menuItemId = menuItemId;
        this.itemName = Objects.requireNonNull(itemName, "itemName");
        this.unitPrice = Objects.requireNonNull(unitPrice, "unitPrice");
        this.quantity = quantity;
    }

    /** unit price x quantity, 2 decimals. */
    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2);
    }

    public Long getId() {
        return id;
    }

    public long getMenuItemId() {
        return menuItemId;
    }

    public String getItemName() {
        return itemName;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public int getQuantity() {
        return quantity;
    }
}
