package com.freshbite.account;

import java.time.Clock;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Decides what happens to each request of a logged-in customer (research.md R4, R5). The rules live
 * here; {@link CustomerSessionFilter} only turns the decision into the HTTP answer.
 * <ol>
 * <li>The account is gone, or its password changed since this login (a staff reset, or a new
 * password chosen in another session) → the session ends and the request goes on as a visitor.</li>
 * <li>A staff reset is waiting and its temporary password has run out (24 hours) → expired.</li>
 * <li>A staff reset is waiting → only the new-password page, log out, static files and the error
 * page go on; everything else must go to "Choose a new password" first (FR-049).</li>
 * <li>Otherwise the request goes on.</li>
 * </ol>
 */
@Service
public class CustomerSessionService {

    /** A page the browser shows, or a background (fetch) request. */
    public enum RequestKind {
        PAGE, FETCH
    }

    /** What the filter knows about a request: its kind, method and path (without the context path). */
    public record CustomerRequest(RequestKind kind, String method, String path) {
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

    public static final String NEW_PASSWORD_PATH = "/account/new-password";
    private static final Set<String> STATIC_FOLDERS = Set.of("/css/", "/js/", "/fonts/", "/images/");

    private final CustomerAccountRepository accounts;
    private final Clock clock;

    public CustomerSessionService(CustomerAccountRepository accounts, Clock clock) {
        this.accounts = accounts;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Decision decide(CustomerPrincipal principal, CustomerRequest request) {
        Optional<CustomerAccount> found = accounts.findById(principal.id());
        if (found.isEmpty() || !CustomerPrincipal.stampOf(found.get().getPasswordHash()).equals(principal.stamp())) {
            return Decision.END_AS_VISITOR;
        }
        CustomerAccount account = found.get();
        if (!account.isMustChooseNewPassword()) {
            return Decision.CONTINUE;
        }
        if (account.temporaryPasswordExpired(clock.instant())) {
            return Decision.EXPIRED;
        }
        return allowedWhileNewPasswordNeeded(request) ? Decision.CONTINUE : Decision.GO_TO_NEW_PASSWORD;
    }

    /** research.md R5: the new-password page, log out, static files and the error page. */
    static boolean allowedWhileNewPasswordNeeded(CustomerRequest request) {
        String path = request.path() == null ? "" : request.path();
        String method = request.method() == null ? "" : request.method();
        if (path.equals(NEW_PASSWORD_PATH)) {
            return method.equals("GET") || method.equals("POST");
        }
        if (path.equals("/logout")) {
            return method.equals("POST");
        }
        if (path.equals("/favicon.ico") || path.equals("/error")) {
            return true;
        }
        return STATIC_FOLDERS.stream().anyMatch(path::startsWith) && !path.contains("..");
    }
}
