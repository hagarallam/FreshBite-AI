package com.freshbite.admin;

/**
 * The answer to a photo upload or removal on a dish card (specs/008 contracts/admin-dish-routes.md
 * "Upload or replace a photo" and "Remove a photo").
 *
 * @param photoUrl         the photo the card shows now: uploaded, else sample, else ""
 * @param hasUploadedPhoto true when the dish has an uploaded photo now
 * @param message          "Photo saved." or "Photo removed."; null when nothing changed
 * @param error            the F5 message for a refused file; null when accepted
 */
public record PhotoChangeResult(long dishId, String photoUrl, boolean hasUploadedPhoto, String message,
        String error) {

    public boolean ok() {
        return error == null;
    }
}
