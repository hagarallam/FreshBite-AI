package com.freshbite.menu;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Shows the menu, filtered by the optional {@code category} (contracts/ui-routes.md "GET /"). No
 * rules here: {@link MenuService#filter(String)} checks the value. The page also loads
 * static/js/menu.js, which filters the dishes in place when a category chip is chosen (F1).
 */
@Controller
public class MenuController {

    static final String PAGE_SCRIPT = "/js/menu.js";

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/")
    public String menu(@RequestParam(name = "category", required = false) String category, Model model) {
        model.addAttribute("menu", menuService.menu(menuService.filter(category)));
        model.addAttribute("pageScript", PAGE_SCRIPT);
        return "menu";
    }
}
