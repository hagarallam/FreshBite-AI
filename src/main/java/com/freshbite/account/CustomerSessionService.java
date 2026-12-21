package com.freshbite.account;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decides what happens to each request of a logged-in customer (research.md R4). The rules live
 * here; {@link CustomerSessionFilter} only turns the decision into the HTTP answer.
 * <ol>
 * <li>The account is gone, or its password hash changed since this login (changed by hand in the
 * database) → the session ends and the request goes on as a visitor.</li>
 * <li>Otherwise the request goes on.</li>
 * </ol>
 */
@Service
public class CustomerSessionService {

    public enum Decision {
        /** Nothing changed: the request goes on as this customer. */
        CONTINUE,
        /** The account is gone or its password changed since this login: end the session, go on as a visitor. */
        END_AS_VISITOR
    }

    private final CustomerAccountRepository accounts;

    public CustomerSessionService(CustomerAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional(readOnly = true)
    public Decision decide(CustomerPrincipal principal) {
        Optional<CustomerAccount> found = accounts.findById(principal.id());
        if (found.isEmpty() || !CustomerPrincipal.stampOf(found.get().getPasswordHash()).equals(principal.stamp())) {
            return Decision.END_AS_VISITOR;
        }
        return Decision.CONTINUE;
    }
}
