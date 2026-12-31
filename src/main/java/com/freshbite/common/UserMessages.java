package com.freshbite.common;

import java.util.Locale;

/**
 * User-facing messages, word for word from docs/REQUIREMENTS.md (F1 to F8; "Order not found."
 * is the F7/SEC-4 wording). See the "Exact messages used by this feature" lists in
 * specs/001-menu-and-cart/data-model.md, specs/002-checkout-and-payment/data-model.md,
 * specs/003-staff-admin/data-model.md, specs/004-customer-accounts/data-model.md and
 * specs/005-sales-reports/data-model.md, plus the feature 006 messages in docs/REQUIREMENTS.md F1 and F3.
 */
public final class UserMessages {

    public static final String MENU_EMPTY = "Our menu is being updated. Please check back soon.";
    public static final String SOLD_OUT = "Sold out";
    public static final String CHOOSE_1_TO_20 = "Choose 1 to 20.";
    public static final String ONLY_N_LEFT = "Sorry, only %d left.";
    public static final String NOT_AVAILABLE = "Sorry, %s is not available right now.";
    public static final String CART_EMPTY = "Your cart is empty.";
    public static final String ADDED_TO_CART = "%s added to your cart.";

    // Menu search (F1, feature 006)
    public static final String NO_DISH_MATCH = "No dishes match \"%s\".";
    public static final String SEARCH_TOO_LONG = "Use up to 100 characters.";

    // Checkout (F3)
    public static final String NAME_INVALID = "Enter your name (2 to 80 characters).";
    public static final String MOBILE_INVALID = "Enter a UAE mobile number, e.g. 0501234567 or +971501234567.";
    public static final String ADDRESS_INVALID = "Enter your delivery address (5 to 300 characters).";
    public static final String NO_LONGER_AVAILABLE = "%s is no longer available.";
    public static final String ORDER_NOT_FOUND = "Order not found.";
    /** Shown on the customer login page when a visitor was sent there from checkout (F3, feature 006). */
    public static final String LOGIN_TO_ORDER = "Log in to place your order.";

    // Card payment (F4)
    public static final String PAYMENT_FAILED = "Payment failed. Try another card or choose cash on delivery.";
    public static final String PAYMENT_NOT_CONFIRMED = "We could not confirm your payment.";
    public static final String CARD_UNAVAILABLE = "Card payment is unavailable right now. Please choose cash on delivery.";

    // Staff admin (F5)
    public static final String STAFF_LOGIN_WRONG = "Wrong username or password.";
    public static final String STAFF_LOGIN_LOCKED = "Too many attempts. Try again in 15 minutes.";
    public static final String STATUS_CHANGE_NOT_ALLOWED = "This status change is not allowed.";
    public static final String PRICE_INVALID = "Enter a price from 0.01 to 10,000.00 with up to 2 decimals.";
    public static final String STOCK_INVALID = "Stock must be 0 to 10,000.";
    public static final String CANCEL_QUESTION = "Cancel order %s?";
    public static final String NEW_ORDERS_NOTICE = "New orders: reload to see them";
    public static final String NO_ORDERS_YET = "No orders yet.";

    // Staff add dishes and dish photos (F5, feature 008)
    public static final String DISH_NAME_INVALID = "Enter a dish name (2 to 80 characters).";
    public static final String DISH_NAME_TAKEN = "A dish with this name already exists.";
    public static final String DISH_DESCRIPTION_INVALID = "Enter a description (2 to 300 characters).";
    public static final String CHOOSE_CATEGORY = "Choose a category.";
    public static final String CHOOSE_PORTION = "Choose a portion.";
    public static final String PHOTO_TYPE_INVALID = "Choose a JPG or PNG photo.";
    public static final String PHOTO_TOO_LARGE = "The photo must be 10 MB or smaller.";
    public static final String DISH_ADDED = "%s added.";
    public static final String PHOTO_SAVED = "Photo saved.";
    public static final String PHOTO_REMOVED = "Photo removed.";
    public static final String REMOVE_PHOTO_QUESTION = "Remove the photo of %s?";

    // Customer accounts (F6) and order history (F7)
    public static final String EMAIL_INVALID = "Enter a valid email address.";
    public static final String EMAIL_TAKEN = "An account with this email already exists. Log in instead.";
    public static final String PASSWORD_WEAK = "Use 10 to 64 characters with at least one letter and one number.";
    public static final String CUSTOMER_LOGIN_WRONG = "Wrong email or password.";
    public static final String CUSTOMER_LOGIN_LOCKED = "Too many attempts. Try again in 15 minutes.";
    public static final String DETAILS_SAVED = "Your details are saved.";
    public static final String PASSWORD_SAME_AS_TEMPORARY = "Choose a password different from the temporary one.";
    public static final String NO_CUSTOMER_ACCOUNT = "No customer account has this email.";
    public static final String RESET_QUESTION = "Reset the password for %s?";
    public static final String TEMPORARY_PASSWORD =
            "Temporary password for %s: %s. Read it to the customer now. It is shown only once and works for 24 hours.";
    public static final String NO_ACCOUNT_ORDERS = "You have no orders yet.";
    public static final String PAYMENT_FAILED_LABEL = "Payment failed";
    public static final String CHOOSE_NEW_PASSWORD = "Choose a new password";

    // Sales reports (F8)
    public static final String REPORT_FROM_AFTER_TO = "The start date must be before the end date.";
    public static final String REPORT_RANGE_TOO_LONG = "Choose a range of up to 366 days.";
    public static final String REPORT_NO_SALES = "No sales in this period.";
    public static final String REPORT_INVALID_DATE = "Enter a valid date.";

    private UserMessages() {
    }

    /** "Sorry, only 5 left." (digits are always 0-9, whatever the server language). */
    public static String onlyNLeft(int stockLeft) {
        return String.format(Locale.ROOT, ONLY_N_LEFT, stockLeft);
    }

    /** "Koshari added to your cart." (F2, UI-7) */
    /** {@code No dishes match "koshary".} with the search text as typed (trimmed). */
    public static String noDishMatch(String searchText) {
        return String.format(Locale.ROOT, NO_DISH_MATCH, searchText);
    }

    public static String addedToCart(String dishName) {
        return String.format(Locale.ROOT, ADDED_TO_CART, dishName);
    }

    /** "Sorry, Hawawshi is not available right now." */
    public static String notAvailable(String dishName) {
        return String.format(Locale.ROOT, NOT_AVAILABLE, dishName);
    }

    /** "Cancel order FB-0007?" (F5: asked before staff cancel an order) */
    public static String cancelQuestion(String orderNumber) {
        return String.format(Locale.ROOT, CANCEL_QUESTION, orderNumber);
    }

    /** "Hawawshi with Cheese added." (F5: a new dish was saved) */
    public static String dishAdded(String dishName) {
        return String.format(Locale.ROOT, DISH_ADDED, dishName);
    }

    /** "Remove the photo of Koshari?" (F5: asked before staff remove an uploaded photo) */
    public static String removePhotoQuestion(String dishName) {
        return String.format(Locale.ROOT, REMOVE_PHOTO_QUESTION, dishName);
    }

    /** "Reset the password for sara@example.com?" (F6: asked before staff reset a password) */
    public static String resetQuestion(String email) {
        return String.format(Locale.ROOT, RESET_QUESTION, email);
    }

    /** The one-time text with a customer's temporary password (F6), shown to staff only. */
    public static String temporaryPassword(String email, String password) {
        return String.format(Locale.ROOT, TEMPORARY_PASSWORD, email, password);
    }

    /** "Om Ali is no longer available." (F3: hidden or sold out when the order is placed) */
    public static String noLongerAvailable(String dishName) {
        return String.format(Locale.ROOT, NO_LONGER_AVAILABLE, dishName);
    }
}
