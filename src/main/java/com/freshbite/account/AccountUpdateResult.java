package com.freshbite.account;

import com.freshbite.common.FormErrors;

/** The answer to "Save details": the saved details, or the wrong fields with their messages. */
public sealed interface AccountUpdateResult {

    record Saved(AccountView view) implements AccountUpdateResult {
    }

    record Invalid(FormErrors errors) implements AccountUpdateResult {
    }
}
