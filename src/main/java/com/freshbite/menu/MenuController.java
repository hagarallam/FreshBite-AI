package com.freshbite.menu;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Shows the menu. No rules here: they live in {@link MenuService}. */
@Controller
public class MenuController {

    private final MenuService menuService;

    public MenuController(MenuService menuService) {
        this.menuService = menuService;
    }

    @GetMapping("/")
    public String menu(Model model) {
        model.addAttribute("menu", menuService.menu());
        return "menu";
    }
}
