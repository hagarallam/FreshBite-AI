package com.freshbite.account;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decides what happens to each request of a logged-in customer (research.md R4, R5). The rules live
 * here; {@link CustomerSessionFilter} only turns the decision into the HTTP answer.
 */
@Service
public class CustomerSessionService {

    /** A page the browser shows, or a background (fetch) request. */
    public enum RequestKind {
        PAGE, FETCH
    }

    public enum Decision {
        /** Nothing changed: the request goes on as this customer. */
        CONTINUE,
        /** The account is gone or its password changed since this login: end the session, go on as a visitor. */
        END_AS_VISITOR,
        /** A staff reset happened and this customer must choose a new password first (FR-049). */
        GO_TO_NEW_PASSWORD,
        /** The temporary password ran out (24 hours, FR-052): end the session and log in again. */
        EXPIRED
    }

    private final CustomerAccountRepository accounts;

    public CustomerSessionService(CustomerAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public Decision decide(CustomerPrincipal principal, RequestKind kind) {
        Optional<CustomerAccount> found = accounts.findById(principal.id());
        if (found.isEmpty() || !CustomerPrincipal.stampOf(found.get().getPasswordHash()).equals(principal.stamp())) {
            return Decision.END_AS_VISITOR;
        }
        return Decision.CONTINUE;
    }
}
