package com.freshbite.admin;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.view.RedirectView;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * The staff login page (F5 US1; contracts/admin-routes.md "Login page"). The form posts to
 * {@code /admin/login}, which Spring Security handles; refused logins come back here with the
 * message and the typed username kept in the session once (StaffLoginFailureHandler).
 */
@Controller
public class AdminLoginController {

    @GetMapping("/admin")
    public View home() {
        return new RedirectView("/admin/orders", true);
    }

    @GetMapping("/admin/login")
    public Object login(@RequestParam(name = "loggedOut", required = false) String loggedOut,
            HttpServletRequest request, Model model) {
        if (StaffPageAdvice.isStaff(SecurityContextHolder.getContext().getAuthentication())) {
            return new RedirectView("/admin/orders", true);
        }
        // The answer to the last refused login is shown once (StaffLoginFailureHandler).
        String loginError = null;
        String username = "";
        HttpSession session = request.getSession(false);
        if (session != null) {
            loginError = (String) session.getAttribute(StaffLoginFailureHandler.SESSION_ERROR);
            Object kept = session.getAttribute(StaffLoginFailureHandler.SESSION_USERNAME);
            username = kept instanceof String text ? text : "";
            session.removeAttribute(StaffLoginFailureHandler.SESSION_ERROR);
            session.removeAttribute(StaffLoginFailureHandler.SESSION_USERNAME);
        }
        model.addAttribute("loginError", loginError);
        model.addAttribute("username", username);
        model.addAttribute("loggedOut", loggedOut != null && loginError == null);
        return "admin/login";
    }
}
