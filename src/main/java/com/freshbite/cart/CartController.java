package com.freshbite.cart;

import java.util.regex.Pattern;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.freshbite.common.DishNotFoundException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Cart pages and forms (contracts/ui-routes.md). This class only translates HTTP: every rule is in
 * {@link CartService}. Only {@code dishId} and (for update) {@code quantity} are read; any price,
 * total or quantity sent to add is ignored. Every form posts, then redirects.
 */
@Controller
@RequestMapping("/cart")
public class CartController {

    /** Session attribute that holds the visitor's {@link Cart}. */
    public static final String SESSION_CART = "cart";

    static final String FLASH_ERROR = "cartError";
    static final String FLASH_ERROR_DISH_ID = "cartErrorDishId";

    private static final Pattern DISH_ID = Pattern.compile("[0-9]{1,18}");

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public String cart(HttpServletRequest request, Model model) {
        model.addAttribute("cartView", cartService.view(existingCart(request)));
        return "cart";
    }

    @PostMapping("/add")
    public String add(@RequestParam(name = "dishId", required = false) String dishId, HttpSession session,
            RedirectAttributes redirect) {
        long id = parseDishId(dishId);
        CartResult result = cartService.addOne(cartOf(session), id);
        flashIfRefused(result, redirect);
        return "redirect:/#dish-" + id;
    }

    @PostMapping("/update")
    public String update(@RequestParam(name = "dishId", required = false) String dishId,
            @RequestParam(name = "quantity", required = false) String quantity, HttpSession session,
            RedirectAttributes redirect) {
        long id = parseDishId(dishId);
        CartResult result = cartService.setQuantity(cartOf(session), id, quantity);
        flashIfRefused(result, redirect);
        return result.dishId() == null ? "redirect:/cart" : "redirect:/cart#line-" + id;
    }

    @PostMapping("/remove")
    public String remove(@RequestParam(name = "dishId", required = false) String dishId, HttpSession session) {
        cartService.remove(cartOf(session), parseDishId(dishId));
        return "redirect:/cart";
    }

    /** The visitor's cart, without creating a session when there is none yet. */
    static Cart existingCart(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object cart = session == null ? null : session.getAttribute(SESSION_CART);
        return cart instanceof Cart existing ? existing : new Cart();
    }

    private static Cart cartOf(HttpSession session) {
        synchronized (session) {
            if (session.getAttribute(SESSION_CART) instanceof Cart existing) {
                return existing;
            }
            Cart cart = new Cart();
            session.setAttribute(SESSION_CART, cart);
            return cart;
        }
    }

    /** A missing or non-numeric dish id can only come from an edited request: 404 page. */
    private static long parseDishId(String raw) {
        if (raw == null || !DISH_ID.matcher(raw.strip()).matches()) {
            throw new DishNotFoundException();
        }
        return Long.parseLong(raw.strip());
    }

    private static void flashIfRefused(CartResult result, RedirectAttributes redirect) {
        if (!result.ok()) {
            redirect.addFlashAttribute(FLASH_ERROR, result.message());
            redirect.addFlashAttribute(FLASH_ERROR_DISH_ID, result.dishId());
        }
    }
}
