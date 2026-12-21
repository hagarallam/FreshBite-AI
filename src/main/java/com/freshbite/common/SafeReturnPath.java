package com.freshbite.common;

import java.util.Set;

/**
 * Where a customer may be sent back to after logging in or signing up ({@code ?from=}): only the
 * menu or the cart. Anything else, including other sites and
 * {@code #anchors}, goes to the menu, so this can never become an open redirect (research.md R7).
 */
public final class SafeReturnPath {

    public static final String MENU = "/";
    private static final Set<String> ALLOWED = Set.of("/", "/cart");

    private SafeReturnPath() {
    }

    public static String of(String from) {
        return from != null && ALLOWED.contains(from) ? from : MENU;
    }
}
