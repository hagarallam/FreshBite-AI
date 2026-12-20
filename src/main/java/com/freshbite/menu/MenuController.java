package com.freshbite.menu;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Shows the menu. No rules here: they live in {@link MenuService}. The page also loads
 * static/js/menu.js, which marks the category chip of the section being read (UI-5).
 */
@Controller
public class MenuController {

    static final String PAGE_SCRIPT = "/js/menu.js";

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/")
    public String menu(Model model) {
        model.addAttribute("menu", menuService.menu());
        model.addAttribute("pageScript", PAGE_SCRIPT);
        return "menu";
    }
}
