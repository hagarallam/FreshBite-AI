package com.freshbite.account;

import com.freshbite.common.FormErrors;

/** The answer to a sign-up: the new account, or the wrong fields with their messages. */
public sealed interface SignUpResult {

    record Created(CustomerAccount account) implements SignUpResult {
    }

    record Invalid(FormErrors errors) implements SignUpResult {
    }
}
