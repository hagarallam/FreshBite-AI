package com.freshbite.admin;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Turns every staff page into the staff shell of layout.html (research.md R13): the staff header
 * instead of the cart button, hidden from search engines, and admin.js from this site.
 */
@ControllerAdvice(basePackages = "com.freshbite.admin")
public class StaffPageAdvice {

    @ModelAttribute("staffPage")
    public boolean staffPage() {
        return true;
    }

    @ModelAttribute("noIndex")
    public boolean noIndex() {
        return true;
    }

    @ModelAttribute("pageScript")
    public String pageScript() {
        return "/js/admin.js";
    }

    /** The staff links and Log out show only to logged-in staff, never on the login page of a visitor. */
    @ModelAttribute("staffLoggedIn")
    public boolean staffLoggedIn() {
        return isStaff(SecurityContextHolder.getContext().getAuthentication());
    }

    /** Which header link gets aria-current="page". */
    @ModelAttribute("staffSection")
    public String staffSection(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.startsWith("/admin/dishes")) {
            return "dishes";
        }
        if (path.startsWith("/admin/customers")) {
            return "customers";
        }
        if (path.startsWith("/admin/reports")) {
            return "reports";
        }
        return path.startsWith("/admin/orders") ? "orders" : null;
    }

    static boolean isStaff(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
