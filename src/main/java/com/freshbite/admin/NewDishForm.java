package com.freshbite.admin;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The add-dish form as staff typed it, and its messages (specs/008 data-model.md {@code NewDishForm}).
 * Holds no rules: {@link AdminMenuService#add} checks the values and fills in the messages.
 */
public final class NewDishForm {

    /** The form's fields from top to bottom: the first wrong one gets focus (FR-019). */
    static final List<String> FIELD_ORDER = List.of("name", "description", "category", "portion", "price", "stock",
            "photo");

    private final String name;
    private final String description;
    private final String category;
    private final String portion;
    private final String price;
    private final String stock;
    private final boolean visible;
    private final Map<String, String> errors = new LinkedHashMap<>();

    /** {@code visible} is the checkbox value: "on" when ticked, otherwise null (or anything else). */
    public NewDishForm(String name, String description, String category, String portion, String price, String stock,
            String visible) {
        this(name, description, category, portion, price, stock, "on".equals(visible));
    }

    private NewDishForm(String name, String description, String category, String portion, String price,
            String stock, boolean visible) {
        this.name = text(name);
        this.description = text(description);
        this.category = text(category);
        this.portion = text(portion);
        this.price = text(price);
        this.stock = text(stock);
        this.visible = visible;
    }

    /** The empty form: "Show on the menu" ticked. */
    public static NewDishForm empty() {
        return new NewDishForm("", "", "", "", "", "", true);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getCategory() {
        return category;
    }

    public String getPortion() {
        return portion;
    }

    public String getPrice() {
        return price;
    }

    public String getStock() {
        return stock;
    }

    public boolean isVisible() {
        return visible;
    }

    /** Field name to message, in form order. */
    public Map<String, String> errors() {
        Map<String, String> ordered = new LinkedHashMap<>();
        for (String field : FIELD_ORDER) {
            if (errors.containsKey(field)) {
                ordered.put(field, errors.get(field));
            }
        }
        return Collections.unmodifiableMap(ordered);
    }

    /** The message for one field, or null. */
    public String error(String field) {
        return errors.get(field);
    }

    public boolean hasErrors() {
        return !errors.isEmpty();
    }

    /** The first wrong field in form order, or null when there is none. */
    public String firstError() {
        for (String field : FIELD_ORDER) {
            if (errors.containsKey(field)) {
                return field;
            }
        }
        return null;
    }

    void reject(String field, String message) {
        errors.putIfAbsent(field, message);
    }
}
