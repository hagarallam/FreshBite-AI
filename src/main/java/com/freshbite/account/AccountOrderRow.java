package com.freshbite.account;

/**
 * One order in "My orders" (F7 FR-031), all ready-made text: {@code 18 Dec 2026, 13:30 Dubai time},
 * "3 items", {@code 160.00 AED}, the plain label and "Paid" / "Not paid".
 *
 * @param statusKey lower-case status code for the pill's colour class only, e.g. "out-for-delivery"
 */
public record AccountOrderRow(
        String orderNumber,
        String placedText,
        String itemsText,
        String totalText,
        String statusLabel,
        String statusKey,
        String paidText) {
}
