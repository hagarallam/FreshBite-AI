package com.freshbite.account;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.freshbite.common.SafeReturnPath;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * The customer login page (F6 US2; contracts/account-routes.md "GET /login"). The form posts to
 * {@code /login}, which Spring Security handles with {@link CustomerAuthenticationProvider}; a
 * refused login comes back here with its message and the typed email shown once.
 */
@Controller
public class CustomerLoginController {

    @GetMapping("/login")
    public Object login(@RequestParam(name = "from", required = false) String from, HttpServletRequest request,
            HttpServletResponse response, Model model) {
        if (AccountHeaderAdvice.isCustomer(SecurityContextHolder.getContext().getAuthentication())) {
            return SignUpController.seeOther("/account");
        }
        String loginError = null;
        String email = "";
        String keptFrom = null;
        HttpSession session = request.getSession(false);
        if (session != null) {
            loginError = (String) session.getAttribute(CustomerLoginFailureHandler.SESSION_ERROR);
            email = session.getAttribute(CustomerLoginFailureHandler.SESSION_EMAIL) instanceof String text ? text : "";
            keptFrom = (String) session.getAttribute(CustomerLoginFailureHandler.SESSION_FROM);
            session.removeAttribute(CustomerLoginFailureHandler.SESSION_ERROR);
            session.removeAttribute(CustomerLoginFailureHandler.SESSION_EMAIL);
            session.removeAttribute(CustomerLoginFailureHandler.SESSION_FROM);
        }
        response.setHeader("Cache-Control", "no-store");
        model.addAttribute("loginError", loginError);
        model.addAttribute("email", email);
        String returnPath = SafeReturnPath.of(from != null ? from : keptFrom);
        model.addAttribute("from", returnPath);
        return "account/login";
    }
}
