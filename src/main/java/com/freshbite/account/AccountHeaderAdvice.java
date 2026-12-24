package com.freshbite.account;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.freshbite.common.SafeReturnPath;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The account links in the header of every non-staff page (research.md R14): "Log in" and "Sign up"
 * for visitors, "My orders", "My account" and "Log out" for a logged-in customer. Staff pages keep
 * their own header (layout.html hides these links when {@code staffPage} is set).
 */
@ControllerAdvice
public class AccountHeaderAdvice {

    @ModelAttribute("customerLoggedIn")
    public boolean customerLoggedIn() {
        return isCustomer(SecurityContextHolder.getContext().getAuthentication());
    }

    /**
     * Where "Log in" and "Sign up" go back to: this page when it is on the allow-list (menu, cart,
     * checkout), otherwise the menu (research.md R7). Never a private order link.
     */
    @ModelAttribute("accountFrom")
    public String accountFrom(HttpServletRequest request) {
        return SafeReturnPath.of(request.getRequestURI().substring(request.getContextPath().length()));
    }

    public static boolean isCustomer(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof CustomerPrincipal
                && authentication.getAuthorities().stream().anyMatch(a -> CustomerPrincipal.ROLE.equals(a.getAuthority()));
    }
}
