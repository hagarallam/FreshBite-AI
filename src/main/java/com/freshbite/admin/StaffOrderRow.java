package com.freshbite.admin;

import com.freshbite.common.UserMessages;

/**
 * One order as the staff list shows it (contracts/admin-routes.md "Order list"). The status is the
 * code (NEW, OUT_FOR_DELIVERY), not the customer label. {@code nextTarget} and {@code nextLabel}
 * are null when staff cannot move the order on.
 */
public record StaffOrderRow(
        String orderNumber,
        String placedText,
        String customerName,
        String mobile,
        String totalText,
        String paymentText,
        boolean paid,
        String status,
        String statusClass,
        String nextTarget,
        String nextLabel,
        boolean canCancel) {

    /** "Cancel order FB-0007?" (F5 Clarifications). */
    public String cancelQuestion() {
        return UserMessages.cancelQuestion(orderNumber);
    }

    /** True when the row has any action: a next step or Cancel (none for DELIVERED or CANCELLED). */
    public boolean hasActions() {
        return nextTarget != null || canCancel;
    }
}
