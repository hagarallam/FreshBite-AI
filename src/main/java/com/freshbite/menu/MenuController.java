package com.freshbite.menu;

import java.util.HashMap;
import java.util.Map;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.freshbite.cart.CartController;
import com.freshbite.cart.CartLineView;
import com.freshbite.cart.CartQuantity;
import com.freshbite.cart.CartService;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Shows the menu, filtered by the optional {@code q} and {@code category} (contracts/ui-routes.md
 * "GET /"). No rules here: {@link MenuService#filter(String, String)} checks both values. The page
 * also loads static/js/menu.js, which filters the dishes in place as the visitor types (F1).
 */
@Controller
public class MenuController {

    static final String PAGE_SCRIPT = "/js/menu.js";

    private final MenuService menuService;
    private final CartService cartService;

    public MenuController(MenuService menuService, CartService cartService) {
        this.menuService = menuService;
        this.cartService = cartService;
    }

    /**
     * The CSRF token is loaded before the page is drawn. The Add forms ask for it, and the first one
     * now comes after the banner, the strip and the chips: by then the first part of the page may
     * already be on its way, and a new session (where the token is kept) can no longer be started.
     */
    @GetMapping("/")
    public String menu(@RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category, CsrfToken csrfToken,
            HttpServletRequest request, Model model) {
        csrfToken.getToken();
        model.addAttribute("menu", menuService.menu(menuService.filter(q, category), inCart(request)));
        model.addAttribute("pageScript", PAGE_SCRIPT);
        return "menu";
    }

    /**
     * What is in the visitor's cart, by dish id, so each card can show "− [n] +" (007, FR-001).
     * Reading the cart never starts a session; the numbers come from {@link CartService#view}.
     */
    private Map<Long, CartQuantity> inCart(HttpServletRequest request) {
        Map<Long, CartQuantity> numbers = new HashMap<>();
        for (CartLineView line : cartService.view(CartController.existingCart(request)).lines()) {
            numbers.put(line.dishId(), new CartQuantity(line.quantity(), line.maxQuantity()));
        }
        return numbers;
    }
}
