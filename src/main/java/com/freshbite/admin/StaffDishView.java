package com.freshbite.admin;

/**
 * One dish card on the staff dishes page (contracts/admin-routes.md "Dishes"). After a refused
 * plain-form save, {@code price}, {@code stock} and {@code visible} hold what staff typed, and the
 * error fields hold the exact F5 messages.
 */
public record StaffDishView(
        long id,
        String name,
        String priceText,
        String price,
        String stock,
        boolean visible,
        boolean soldOut,
        String priceError,
        String stockError) {

    public boolean hidden() {
        return !visible;
    }

    public boolean hasErrors() {
        return priceError != null || stockError != null;
    }
}
