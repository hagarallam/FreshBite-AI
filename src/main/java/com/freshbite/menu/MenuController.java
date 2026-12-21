package com.freshbite.menu;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Shows the menu, filtered by the optional {@code q} and {@code category} (contracts/ui-routes.md
 * "GET /"). No rules here: {@link MenuService#filter(String, String)} checks both values. The page
 * also loads static/js/menu.js, which filters the dishes in place as the visitor types (F1).
 */
@Controller
public class MenuController {

    static final String PAGE_SCRIPT = "/js/menu.js";

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    /**
     * The CSRF token is loaded before the page is drawn. The Add forms ask for it, and the first one
     * now comes after the banner, the strip and the chips: by then the first part of the page may
     * already be on its way, and a new session (where the token is kept) can no longer be started.
     */
    @GetMapping("/")
    public String menu(@RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category, CsrfToken csrfToken,
            Model model) {
        csrfToken.getToken();
        model.addAttribute("menu", menuService.menu(menuService.filter(q, category)));
        model.addAttribute("pageScript", PAGE_SCRIPT);
        return "menu";
    }
}
