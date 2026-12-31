package com.freshbite.admin;

import com.freshbite.common.UserMessages;

/**
 * One dish card on the staff dishes page (contracts/admin-routes.md "Dishes"). After a refused
 * plain-form save, {@code price}, {@code stock} and {@code visible} hold what staff typed, and the
 * error fields hold the exact F5 messages.
 *
 * <p>Feature 008 (specs/008 data-model.md {@code StaffDishView}):
 *
 * @param photoUrl         the uploaded photo, else the sample photo, else ""
 * @param placeholderUrl   the category placeholder, shown when {@code photoUrl} is ""
 * @param hasUploadedPhoto true when staff uploaded a photo: "Remove photo" is shown
 * @param photoError       the F5 message after a refused plain-form upload to this dish; else null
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
        String stockError,
        String photoUrl,
        String placeholderUrl,
        boolean hasUploadedPhoto,
        String photoError) {

    public boolean hidden() {
        return !visible;
    }

    public boolean hasErrors() {
        return priceError != null || stockError != null;
    }

    /** The photo the card shows: the uploaded or sample photo, else the category placeholder. */
    public String shownPhotoUrl() {
        return photoUrl == null || photoUrl.isEmpty() ? placeholderUrl : photoUrl;
    }

    /** "Remove the photo of [item]?" (F5). */
    public String removeQuestion() {
        return UserMessages.removePhotoQuestion(name);
    }

    /** The same card with a refused photo upload's message. */
    StaffDishView withPhotoError(String message) {
        return new StaffDishView(id, name, priceText, price, stock, visible, soldOut, priceError, stockError,
                photoUrl, placeholderUrl, hasUploadedPhoto, message);
    }
}
