package com.freshbite.account;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.freshbite.common.FormErrors;
import com.freshbite.common.SafeReturnPath;
import com.freshbite.common.UserMessages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * "My account" (F6 US4; contracts/account-routes.md "GET/POST /account"). Two ways in, same rules
 * ({@link AccountService}): static/js/account.js saves in the background and gets JSON; without
 * JavaScript the form posts and gets 303 back to this page with a one-time message.
 */
@Controller
@RequestMapping("/account")
public class AccountController {

    static final String FETCH_HEADER = "X-Requested-With=fetch";
    static final String PAGE_SCRIPT = "/js/account.js";
    static final String FLASH_SAVED = "detailsSaved";

    private final AccountService accountService;
    private final NewPasswordService newPasswords;
    private final CustomerSessions customerSessions;

    public AccountController(AccountService accountService, NewPasswordService newPasswords,
            CustomerSessions customerSessions) {
        this.accountService = accountService;
        this.newPasswords = newPasswords;
        this.customerSessions = customerSessions;
    }

    /** Only these fields are read from the form: never the email or anything else. */
    @InitBinder("accountForm")
    void allowedFields(WebDataBinder binder) {
        binder.setAllowedFields("name", "mobile", "defaultAddress");
    }

    @GetMapping
    public String page(Model model, HttpServletResponse response) {
        AccountView view = current();
        boolean saved = Boolean.TRUE.equals(model.getAttribute(FLASH_SAVED));
        return page(view, AccountForm.of(view), FormErrors.none(), saved, model, response);
    }

    @PostMapping
    public Object save(@ModelAttribute("accountForm") AccountForm form, RedirectAttributes redirect, Model model,
            HttpServletResponse response) {
        return switch (accountService.update(currentId(), form)) {
            case AccountUpdateResult.Saved saved -> {
                redirect.addFlashAttribute(FLASH_SAVED, true);
                yield SignUpController.seeOther("/account");
            }
            case AccountUpdateResult.Invalid invalid -> page(current(), form, invalid.errors(), false, model, response);
        };
    }

    @PostMapping(headers = FETCH_HEADER, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> saveInBackground(@ModelAttribute("accountForm") AccountForm form) {
        Map<String, Object> body = new LinkedHashMap<>();
        switch (accountService.update(currentId(), form)) {
            case AccountUpdateResult.Saved saved -> {
                body.put("saved", true);
                body.put("message", UserMessages.DETAILS_SAVED);
                body.put("name", saved.view().name());
                body.put("mobile", saved.view().mobile());
                body.put("defaultAddress", saved.view().defaultAddress());
                return ResponseEntity.ok(body);
            }
            case AccountUpdateResult.Invalid invalid -> {
                body.put("fieldErrors", invalid.errors().fields());
                return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(body);
            }
        }
    }

    // ---------- Choose a new password after a staff reset (US7, FR-049 to FR-052) ----------

    @GetMapping("/new-password")
    public Object newPasswordPage(Model model, HttpServletResponse response) {
        if (!newPasswords.needed(currentId())) {
            return SignUpController.seeOther("/account");
        }
        return newPasswordPage(null, model, response);
    }

    /**
     * Saved: this session is logged in again with the new password (a new session id and stamp, the
     * cart kept), then goes on to the page the customer was going to, or the menu. The account's
     * other sessions end on their next request (research.md R4).
     */
    @PostMapping("/new-password")
    public Object chooseNewPassword(@RequestParam(name = "password", required = false) String password, Model model,
            HttpServletRequest request, HttpServletResponse response) {
        return switch (newPasswords.choose(currentId(), password)) {
            case NewPasswordResult.Saved saved -> {
                String target = rememberedTarget(request);
                customerSessions.logIn(request, response, saved.account());
                yield SignUpController.seeOther(target);
            }
            case NewPasswordResult.Invalid invalid -> newPasswordPage(invalid.message(), model, response);
            case NewPasswordResult.Refused refused when refused == NewPasswordResult.Refused.EXPIRED -> {
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.invalidate();
                }
                SecurityContextHolder.clearContext();
                yield SignUpController.seeOther("/login");
            }
            case NewPasswordResult.Refused refused -> SignUpController.seeOther("/account");
        };
    }

    private String newPasswordPage(String error, Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        model.addAttribute("passwordError", error);
        return "account/new-password";
    }

    /** The safe page remembered when the customer was sent here (research.md R5, R7), else the menu. */
    private static String rememberedTarget(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return SafeReturnPath.MENU;
        }
        Object target = session.getAttribute(CustomerSessionFilter.NEW_PASSWORD_TARGET);
        session.removeAttribute(CustomerSessionFilter.NEW_PASSWORD_TARGET);
        return SafeReturnPath.of(target instanceof String text ? text : null);
    }

    private String page(AccountView view, AccountForm form, FormErrors errors, boolean saved, Model model,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        model.addAttribute("account", view);
        model.addAttribute("accountForm", form);
        model.addAttribute("errors", errors);
        model.addAttribute("savedMessage", saved ? UserMessages.DETAILS_SAVED : null);
        model.addAttribute("pageScript", PAGE_SCRIPT);
        return "account/account";
    }

    private AccountView current() {
        return accountService.view(currentId())
                .orElseThrow(() -> new IllegalStateException("No such customer account"));
    }

    private static long currentId() {
        Long id = CustomerPrincipal.currentId();
        if (id == null) {
            throw new IllegalStateException("Account pages need a logged-in customer");
        }
        return id;
    }
}
