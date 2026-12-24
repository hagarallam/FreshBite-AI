package com.freshbite.account;

import com.freshbite.common.UserMessages;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * The status label a customer sees in their account (F7, research.md R12): a card order cancelled
 * without payment reads "Payment failed"; every other order reads its plain label (002 FR-019a).
 * Display only: the stored status never changes. The private-link page keeps its own label.
 */
public final class CustomerStatusLabel {

    private CustomerStatusLabel() {
    }

    public static String of(CustomerOrder order) {
        if (order.getPaymentMethod() == PaymentMethod.CARD && order.getStatus() == OrderStatus.CANCELLED
                && !order.isPaid()) {
            return UserMessages.PAYMENT_FAILED_LABEL;
        }
        return order.getStatus().customerLabel();
    }
}
