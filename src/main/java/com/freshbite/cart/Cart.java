package com.freshbite.cart;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A visitor's cart, kept in their session (session attribute {@code cart}). It holds only dish ids
 * and quantities, never names, prices or totals (FR-010, data-model.md "Cart").
 *
 * <p>Only {@link CartService} changes it (the changing methods are package-private). Changes are
 * synchronized on the cart because one visitor can send two requests at once.
 */
public class Cart implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** dish id to quantity; insertion order is the order shown on the cart page. */
    private final LinkedHashMap<Long, Integer> lines = new LinkedHashMap<>();

    /** A read-only copy of the lines. */
    public synchronized Map<Long, Integer> lines() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(lines));
    }

    synchronized int quantityOf(long dishId) {
        return lines.getOrDefault(dishId, 0);
    }

    synchronized boolean contains(long dishId) {
        return lines.containsKey(dishId);
    }

    synchronized void put(long dishId, int quantity) {
        lines.put(dishId, quantity);
    }

    synchronized void remove(long dishId) {
        lines.remove(dishId);
    }

    synchronized void clear() {
        lines.clear();
    }
}
