package com.freshbite.account;

/** The answer to "Choose a new password" (F6 US7, FR-049 to FR-052). */
public sealed interface NewPasswordResult permits NewPasswordResult.Saved, NewPasswordResult.Invalid,
        NewPasswordResult.Refused {

    NewPasswordResult NOT_NEEDED = Refused.NOT_NEEDED;
    NewPasswordResult EXPIRED = Refused.EXPIRED;

    /** Saved: the account now has the customer's own password. */
    record Saved(CustomerAccount account) implements NewPasswordResult {
    }

    /** Not saved: the message to show under the field. */
    record Invalid(String message) implements NewPasswordResult {
    }

    enum Refused implements NewPasswordResult {
        /** No staff reset is waiting: there is nothing to choose. */
        NOT_NEEDED,
        /** The temporary password ran out (24 hours): log in is no longer possible with it. */
        EXPIRED
    }
}
