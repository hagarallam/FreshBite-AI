package com.freshbite.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

/**
 * One placed order (table {@code customer_order}, data-model.md "Entity: CustomerOrder").
 *
 * <p>The rules that decide when an order is created, paid or cancelled live in
 * {@code OrderService} and {@code PaymentService}; this class only holds the data and refuses
 * status changes that R-3 / F4 never allow. Its {@link #toString()} never contains the name,
 * mobile or address (PRI-3).
 */
@Entity
@Table(name = "customer_order",
        indexes = {
            @Index(name = "ix_order_status_created", columnList = "status, created_at"),
            // The staff list, newest first (F5, research.md R6).
            @Index(name = "ix_order_created", columnList = "created_at, id"),
            // The orders of one customer, newest first (F6, specs/004-customer-accounts/data-model.md).
            @Index(name = "ix_order_customer", columnList = "customer_id, created_at, id")
        })
public class CustomerOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The random private link id (UUID text, R-8). Set once, never changed. */
    @Column(name = "public_id", nullable = false, unique = true, length = 36, updatable = false)
    private String publicId;

    /** "FB-0007": set right after the first save, from the id (research.md R6). */
    @Column(name = "order_number", unique = true, length = 12)
    private String orderNumber;

    /** The account the order was placed from (F6), or null for a guest order. Set once, when placed. */
    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "customer_name", nullable = false, length = 80)
    private String customerName;

    /** Always the international form +9715X + 7 digits (FR-006). */
    @Column(name = "mobile", nullable = false, length = 13)
    private String mobile;

    @Column(name = "address", nullable = false, length = 300)
    private String address;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "payment_method", nullable = false, length = 10)
    private PaymentMethod paymentMethod;

    /** True only after the server confirmed the payment with the provider (R-6). */
    @Column(name = "paid", nullable = false)
    private boolean paid;

    /** The provider's session id (Stripe "cs_..." or the practice page's "sim_..."); card orders only. */
    @Column(name = "stripe_session_id", unique = true, length = 255)
    private String stripeSessionId;

    /** Sum of the lines, AED, 2 decimals, worked out by the server (R-1). */
    @Column(name = "total", nullable = false, precision = 9, scale = 2)
    private BigDecimal total = new BigDecimal("0.00");

    /** Stored in UTC, shown in Dubai time (R-7). */
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderLine> lines = new ArrayList<>();

    protected CustomerOrder() {
        // for JPA
    }

    public CustomerOrder(String publicId, String customerName, String mobile, String address,
            PaymentMethod paymentMethod, OrderStatus status, Instant createdAt) {
        this.publicId = Objects.requireNonNull(publicId, "publicId");
        this.customerName = Objects.requireNonNull(customerName, "customerName");
        this.mobile = Objects.requireNonNull(mobile, "mobile");
        this.address = Objects.requireNonNull(address, "address");
        this.paymentMethod = Objects.requireNonNull(paymentMethod, "paymentMethod");
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    /** Adds a line with the dish name and price copied as they are now (R-5), and updates the total. */
    public void addLine(long menuItemId, String itemName, BigDecimal unitPrice, int quantity) {
        OrderLine line = new OrderLine(this, menuItemId, itemName, unitPrice, quantity);
        lines.add(line);
        total = total.add(line.lineTotal());
    }

    /** "FB-0007" from the database id; "FB-10000" after FB-9999 (FR-015). */
    public void assignOrderNumber() {
        if (id == null) {
            throw new IllegalStateException("The order must be saved before it gets a number");
        }
        orderNumber = String.format(Locale.ROOT, "FB-%04d", id);
    }

    /** Moves to the next status; a change that R-3 / F4 do not allow is refused. */
    public void moveTo(OrderStatus next) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException("This status change is not allowed: " + status + " -> " + next);
        }
        status = next;
    }

    /** The provider confirmed the payment (R-6). */
    public void markPaid() {
        paid = true;
    }

    public void setStripeSessionId(String stripeSessionId) {
        this.stripeSessionId = stripeSessionId;
    }

    public Long getId() {
        return id;
    }

    public String getPublicId() {
        return publicId;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public Long getCustomerId() {
        return customerId;
    }

    /** Links the order to the logged-in account that places it (F6 FR-023); only before it is saved. */
    public void linkToCustomer(Long customerId) {
        if (this.id != null) {
            throw new IllegalStateException("An order's account is set only when it is placed");
        }
        this.customerId = customerId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getMobile() {
        return mobile;
    }

    public String getAddress() {
        return address;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public boolean isPaid() {
        return paid;
    }

    public String getStripeSessionId() {
        return stripeSessionId;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<OrderLine> getLines() {
        return Collections.unmodifiableList(lines);
    }

    /** Order number and state only: never the name, mobile or address (PRI-3). */
    @Override
    public String toString() {
        return "CustomerOrder[" + orderNumber + ", " + status + ", " + paymentMethod + ", paid=" + paid + "]";
    }
}
