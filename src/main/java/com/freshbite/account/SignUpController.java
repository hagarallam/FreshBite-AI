package com.freshbite.account;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.common.FormErrors;
import com.freshbite.common.SafeReturnPath;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The sign-up page (F6 US1; contracts/account-routes.md "GET/POST /signup"). This class only
 * translates HTTP; the rules are in {@link SignUpService}. Staff never reach it (403, SecurityConfig).
 */
@Controller
@RequestMapping("/signup")
public class SignUpController {

    private final SignUpService signUpService;
    private final CustomerSessions sessions;

    public SignUpController(SignUpService signUpService, CustomerSessions sessions) {
        this.signUpService = signUpService;
        this.sessions = sessions;
    }

    /** Only these fields are read from the form (FR-011). */
    @InitBinder("signUpForm")
    void allowedFields(WebDataBinder binder) {
        binder.setAllowedFields("name", "email", "mobile", "password", "defaultAddress");
    }

    @GetMapping
    public Object page(@RequestParam(name = "from", required = false) String from, HttpServletResponse response,
            Model model) {
        if (loggedIn()) {
            return seeOther("/account");
        }
        return page(new SignUpForm(), FormErrors.none(), from, response, model);
    }

    @PostMapping
    public Object signUp(@ModelAttribute("signUpForm") SignUpForm form,
            @RequestParam(name = "from", required = false) String from, HttpServletRequest request,
            HttpServletResponse response, Model model) {
        if (loggedIn()) {
            return seeOther("/account");
        }
        return switch (signUpService.signUp(form)) {
            case SignUpResult.Created created -> {
                sessions.logIn(request, response, created.account());
                yield seeOther(SafeReturnPath.of(from));
            }
            case SignUpResult.Invalid invalid -> {
                form.forgetPassword();
                yield page(form, invalid.errors(), from, response, model);
            }
        };
    }

    private static String page(SignUpForm form, FormErrors errors, String from, HttpServletResponse response,
            Model model) {
        // Account pages are never kept in the browser's cache (research.md R16).
        response.setHeader("Cache-Control", "no-store");
        model.addAttribute("signUpForm", form);
        model.addAttribute("errors", errors);
        model.addAttribute("from", SafeReturnPath.of(from));
        return "account/signup";
    }

    private static boolean loggedIn() {
        return AccountHeaderAdvice.isCustomer(SecurityContextHolder.getContext().getAuthentication());
    }

    static RedirectView seeOther(String path) {
        RedirectView redirect = new RedirectView(path, true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        redirect.setExposeModelAttributes(false);
        return redirect;
    }
}
