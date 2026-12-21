package com.freshbite.common;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The wrong fields of a form, in the order the form shows them, each with its exact message from
 * docs/REQUIREMENTS.md. Pages use {@link #has}, {@link #field} and {@link #firstField} (which gets
 * the focus, UI-10); background requests send {@link #fields} as JSON.
 */
public final class FormErrors {

    private final Map<String, String> fields = new LinkedHashMap<>();

    public static FormErrors none() {
        return new FormErrors();
    }

    public FormErrors add(String field, String message) {
        fields.putIfAbsent(field, message);
        return this;
    }

    public boolean any() {
        return !fields.isEmpty();
    }

    public boolean has(String field) {
        return fields.containsKey(field);
    }

    /** The message for one field, or null. */
    public String field(String field) {
        return fields.get(field);
    }

    /** The first wrong field in form order, or null. */
    public String firstField() {
        return fields.isEmpty() ? null : fields.keySet().iterator().next();
    }

    public Map<String, String> fields() {
        return Collections.unmodifiableMap(fields);
    }
}
