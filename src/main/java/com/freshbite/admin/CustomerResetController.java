package com.freshbite.admin;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.account.AccountFieldRules;
import com.freshbite.common.UserMessages;

import jakarta.servlet.http.HttpServletResponse;

/**
 * The staff reset of a customer password (F6 US7; contracts/account-routes.md "Staff reset";
 * research.md R13). The rules live in {@link CustomerPasswordResetService}. The lookup is a POST, so
 * an email never appears in an address. Without JavaScript: form → question page → Yes → 303 to a
 * page that shows the temporary password once. With admin.js: the same steps as JSON. Every answer
 * is {@code no-store}.
 */
@Controller
@RequestMapping("/admin/customers/reset")
public class CustomerResetController {

    static final String FLASH_TEXT = "temporaryPasswordText";
    private static final String FETCH = "X-Requested-With=fetch";

    private final CustomerPasswordResetService resets;

    public CustomerResetController(CustomerPasswordResetService resets) {
        this.resets = resets;
    }

    @GetMapping
    public String form(Model model, HttpServletResponse response) {
        return form("", null, model, response);
    }

    @PostMapping("/lookup")
    public String lookup(@RequestParam(name = "email", required = false) String email, Model model,
            HttpServletResponse response) {
        Optional<String> found = resets.find(email);
        if (found.isEmpty()) {
            return form(typed(email), UserMessages.NO_CUSTOMER_ACCOUNT, model, response);
        }
        noStore(response);
        model.addAttribute("email", found.get());
        model.addAttribute("question", UserMessages.resetQuestion(found.get()));
        return "admin/customer-reset-question";
    }

    @PostMapping(path = "/lookup", headers = FETCH, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public Map<String, Object> lookupInBackground(@RequestParam(name = "email", required = false) String email,
            HttpServletResponse response) {
        noStore(response);
        Map<String, Object> body = new LinkedHashMap<>();
        Optional<String> found = resets.find(email);
        body.put("found", found.isPresent());
        if (found.isPresent()) {
            body.put("email", found.get());
            body.put("question", UserMessages.resetQuestion(found.get()));
        } else {
            body.put("message", UserMessages.NO_CUSTOMER_ACCOUNT);
        }
        return body;
    }

    @PostMapping
    public Object reset(@RequestParam(name = "email", required = false) String email, RedirectAttributes flash,
            Model model, HttpServletResponse response) {
        Optional<CustomerPasswordResetService.TemporaryPassword> done = resets.reset(email);
        if (done.isEmpty()) {
            return form(typed(email), UserMessages.NO_CUSTOMER_ACCOUNT, model, response);
        }
        noStore(response);
        // Kept in the session only until the next page shows it; a reload shows the form again.
        flash.addFlashAttribute(FLASH_TEXT, done.get().message());
        RedirectView view = new RedirectView("/admin/customers/reset/done", true);
        view.setStatusCode(HttpStatus.SEE_OTHER);
        return view;
    }

    @PostMapping(headers = FETCH, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> resetInBackground(
            @RequestParam(name = "email", required = false) String email, HttpServletResponse response) {
        noStore(response);
        Map<String, Object> body = new LinkedHashMap<>();
        Optional<CustomerPasswordResetService.TemporaryPassword> done = resets.reset(email);
        if (done.isEmpty()) {
            body.put("found", false);
            body.put("message", UserMessages.NO_CUSTOMER_ACCOUNT);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
        }
        body.put("reset", true);
        body.put("message", done.get().message());
        return ResponseEntity.ok(body);
    }

    @GetMapping("/done")
    public Object done(Model model, HttpServletResponse response) {
        noStore(response);
        Object text = model.getAttribute(FLASH_TEXT);
        if (!(text instanceof String message)) {
            RedirectView view = new RedirectView("/admin/customers/reset", true);
            view.setStatusCode(HttpStatus.SEE_OTHER);
            return view;
        }
        model.addAttribute("temporaryText", message);
        return "admin/customer-reset-done";
    }

    private static String form(String email, String error, Model model, HttpServletResponse response) {
        noStore(response);
        model.addAttribute("email", email);
        model.addAttribute("emailError", error);
        return "admin/customer-reset";
    }

    /** The typed email, kept in the field after "not found", cut to the longest possible email. */
    private static String typed(String email) {
        String value = email == null ? "" : email.strip();
        return value.length() > AccountFieldRules.EMAIL_MAX ? value.substring(0, AccountFieldRules.EMAIL_MAX) : value;
    }

    private static void noStore(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
    }
}
