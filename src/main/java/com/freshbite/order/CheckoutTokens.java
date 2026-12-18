package com.freshbite.order;

import java.io.Serial;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.servlet.http.HttpSession;

/**
 * One-time checkout form tokens, kept in the session (research.md R7, FR-017). Each checkout page
 * gets a new token; a token places at most one order. Sending the same form again (a double press,
 * or two tabs) leads to the first order's next page instead of a second order. The last 5 tokens
 * are kept.
 */
public final class CheckoutTokens implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    static final String SESSION_ATTRIBUTE = "checkoutTokens";
    private static final int KEEP = 5;
    private static final String UNUSED = "";
    private static final String IN_PROGRESS = "…";

    /** token → "" (not used yet), "…" (being placed now) or where its order's visitor was sent. */
    private final LinkedHashMap<String, String> tokens = new LinkedHashMap<>() {
        @Serial
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > KEEP;
        }
    };

    /** What a posted token means. */
    public enum State { UNKNOWN, CLAIMED, ALREADY_USED }

    public record Claim(State state, String redirect) {
    }

    public static CheckoutTokens of(HttpSession session) {
        synchronized (session) {
            if (session.getAttribute(SESSION_ATTRIBUTE) instanceof CheckoutTokens existing) {
                return existing;
            }
            CheckoutTokens tokens = new CheckoutTokens();
            session.setAttribute(SESSION_ATTRIBUTE, tokens);
            return tokens;
        }
    }

    /** A new token for a new checkout page. */
    public synchronized String issue() {
        String token = UUID.randomUUID().toString();
        tokens.put(token, UNUSED);
        return token;
    }

    /**
     * Claims a token for placing one order. A second claim of the same token waits (up to 5 s) for
     * the first one to finish and is then sent where the first one went.
     */
    public synchronized Claim claim(String token) throws InterruptedException {
        if (token == null || !tokens.containsKey(token)) {
            return new Claim(State.UNKNOWN, null);
        }
        long giveUpAt = System.nanoTime() + 5_000_000_000L;
        while (IN_PROGRESS.equals(tokens.get(token)) && System.nanoTime() < giveUpAt) {
            wait(100);
        }
        String value = tokens.get(token);
        if (value == null || IN_PROGRESS.equals(value)) {
            return new Claim(State.UNKNOWN, null);
        }
        if (!UNUSED.equals(value)) {
            return new Claim(State.ALREADY_USED, value);
        }
        tokens.put(token, IN_PROGRESS);
        return new Claim(State.CLAIMED, null);
    }

    /** The order was placed: later posts of this token go to {@code redirect}. */
    public synchronized void used(String token, String redirect) {
        tokens.put(token, redirect);
        notifyAll();
    }

    /** The order was refused: the token may be used again for the corrected form. */
    public synchronized void release(String token) {
        if (IN_PROGRESS.equals(tokens.get(token))) {
            tokens.put(token, UNUSED);
        }
        notifyAll();
    }
}
