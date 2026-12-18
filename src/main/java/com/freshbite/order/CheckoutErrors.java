package com.freshbite.order;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Why an order was not placed, in the order the checks run (contracts/ui-routes.md
 * "POST /checkout"): an empty cart, then each wrong field (name, mobile, address), then each cart
 * line that cannot be ordered. Every text is an exact message from docs/REQUIREMENTS.md.
 */
public class CheckoutErrors {

    private final Map<String, String> fields = new LinkedHashMap<>();
    private final Map<Long, String> lines = new LinkedHashMap<>();
    private String formMessage;
    private boolean cartEmpty;

    public static CheckoutErrors none() {
        return new CheckoutErrors();
    }

    void cartIsEmpty(String message) {
        cartEmpty = true;
        formMessage = message;
    }

    void field(String field, String message) {
        fields.put(field, message);
    }

    void line(long dishId, String message) {
        lines.put(dishId, message);
    }

    void form(String message) {
        formMessage = message;
    }

    public boolean any() {
        return cartEmpty || formMessage != null || !fields.isEmpty() || !lines.isEmpty();
    }

    /** The message for one field ("name", "mobile", "address"), or null. */
    public String field(String field) {
        return fields.get(field);
    }

    public boolean has(String field) {
        return fields.containsKey(field);
    }

    /** The first wrong field, which gets the focus (UI-10); null when every field is right. */
    public String firstField() {
        return fields.isEmpty() ? null : fields.keySet().iterator().next();
    }

    public Map<String, String> fields() {
        return Collections.unmodifiableMap(fields);
    }

    /** The message for one cart line (by dish id), or null. */
    public String line(Long dishId) {
        return dishId == null ? null : lines.get(dishId);
    }

    public Map<Long, String> lines() {
        return Collections.unmodifiableMap(lines);
    }

    /** A message about the whole form (empty cart, card payment unavailable), or null. */
    public String formMessage() {
        return formMessage;
    }

    public boolean cartEmpty() {
        return cartEmpty;
    }

    /** The first problem, in check order. */
    public String firstMessage() {
        List<String> all = new ArrayList<>();
        if (formMessage != null) {
            all.add(formMessage);
        }
        all.addAll(fields.values());
        all.addAll(lines.values());
        return all.isEmpty() ? null : all.get(0);
    }
}
