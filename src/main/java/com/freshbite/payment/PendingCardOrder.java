package com.freshbite.payment;

import jakarta.servlet.http.HttpSession;

/**
 * Remembers, in the visitor's session, the card order this browser placed and has not paid yet
 * (session attribute {@code pendingCardOrder}, data-model.md "Session data"). Only this browser
 * gets its cart and details back after a failed payment (FR-030); a stranger with the order link
 * does not.
 */
public final class PendingCardOrder {

    public static final String SESSION_ATTRIBUTE = "pendingCardOrder";

    private PendingCardOrder() {
    }

    /** The public id of this session's unpaid card order, or null. */
    public static String of(HttpSession session) {
        if (session == null) {
            return null;
        }
        return session.getAttribute(SESSION_ATTRIBUTE) instanceof String publicId ? publicId : null;
    }

    public static void set(HttpSession session, String publicId) {
        session.setAttribute(SESSION_ATTRIBUTE, publicId);
    }

    /** True when this session placed the order {@code publicId}. */
    public static boolean is(HttpSession session, String publicId) {
        return publicId != null && publicId.equals(of(session));
    }

    public static void clear(HttpSession session) {
        if (session != null) {
            session.removeAttribute(SESSION_ATTRIBUTE);
        }
    }
}
