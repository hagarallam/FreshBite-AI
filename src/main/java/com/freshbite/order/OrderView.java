package com.freshbite.order;

import java.util.List;

/**
 * An order as the confirmation page shows it (FR-019, FR-019a). Everything is ready-made text:
 * AED amounts, the plain status label (never the code), Dubai time.
 *
 * @param statusKey lower-case status code for the pill's colour class only, e.g. "new"
 */
public record OrderView(
        String publicId,
        String orderNumber,
        String statusLabel,
        String statusKey,
        boolean awaitingPayment,
        boolean cancelled,
        boolean received,
        String paymentMethodText,
        boolean paid,
        String placedText,
        List<OrderLineView> lines,
        String totalText,
        String customerName,
        String mobile,
        String address) {

    public OrderView {
        lines = List.copyOf(lines);
    }
}
