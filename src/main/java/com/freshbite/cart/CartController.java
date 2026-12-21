package com.freshbite.cart;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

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
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;
import org.springframework.web.util.UriComponentsBuilder;

import com.freshbite.common.DishNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuFilter;
import com.freshbite.menu.MenuService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * Cart pages and forms (contracts/ui-routes.md). This class only translates HTTP: every rule is in
 * {@link CartService}. Only {@code dishId} and (for update) {@code quantity} are read; any price,
 * total or quantity sent to add is ignored.
 *
 * <p>Two ways in, same rules (UI-7, UI-8): static/js/cart.js sends the form in the background with
 * the header {@code X-Requested-With: fetch} and gets a {@link CartActionResponse} as JSON, so the
 * page never reloads or moves. Without JavaScript the same form posts normally and redirects back
 * (Post/Redirect/Get), never to an {@code #anchor}.
 */
@Controller
@RequestMapping("/cart")
public class CartController {

    /** Session attribute that holds the visitor's {@link Cart}. */
    public static final String SESSION_CART = "cart";

    static final String FLASH_ERROR = "cartError";
    static final String FLASH_ERROR_DISH_ID = "cartErrorDishId";

    /** Header that static/js/cart.js sends with every background request. */
    static final String FETCH_HEADER = "X-Requested-With=fetch";

    /** The only {@code returnTo} value that goes back to the menu (007, research.md R3). */
    static final String RETURN_TO_MENU = "menu";

    private static final Pattern DISH_ID = Pattern.compile("[0-9]{1,18}");

    private final CartService cartService;
    private final MenuService menuService;

    public CartController(CartService cartService, MenuService menuService) {
        this.cartService = cartService;
        this.menuService = menuService;
    }

    @GetMapping
    public String cart(HttpServletRequest request, Model model) {
        model.addAttribute("cartView", cartService.view(existingCart(request)));
        return "cart";
    }

    /**
     * Without JavaScript: adds one and goes back to the menu with the same checked search text and
     * category (research.md R2), with 303 and never an {@code #anchor}. Only values that
     * {@link MenuService#filter(String, String)} accepts go into the address.
     */
    @PostMapping("/add")
    public RedirectView add(@RequestParam(name = "dishId", required = false) String dishId,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category, HttpSession session,
            RedirectAttributes redirect) {
        long id = parseDishId(dishId);
        CartResult result = cartService.addOne(cartOf(session), id);
        flashIfRefused(result, redirect);
        return seeOther(menuAddress(menuService.filter(q, category)));
    }

    /** {@code /}, plus {@code q} and {@code category} when set, form-encoded like a browser does. */
    private static String menuAddress(MenuFilter filter) {
        UriComponentsBuilder address = UriComponentsBuilder.fromPath("/");
        if (!filter.query().isEmpty()) {
            address.queryParam("q", URLEncoder.encode(filter.query(), StandardCharsets.UTF_8));
        }
        if (filter.category() != null) {
            address.queryParam("category", filter.categoryKey());
        }
        return address.build(true).toUriString();
    }

    private static RedirectView seeOther(String address) {
        RedirectView view = new RedirectView(address, true);
        view.setStatusCode(HttpStatus.SEE_OTHER);
        view.setExposeModelAttributes(false);
        view.setExpandUriTemplateVariables(false);
        return view;
    }

    @PostMapping(path = "/add", headers = FETCH_HEADER, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<CartActionResponse> addInBackground(
            @RequestParam(name = "dishId", required = false) String dishId, HttpSession session) {
        long id = parseDishId(dishId);
        Cart cart = cartOf(session);
        CartResult result = cartService.addOne(cart, id);
        return answer(cart, id, result, true);
    }

    /**
     * Without JavaScript: sets the quantity. The dish card's + and − send {@code returnTo=menu} and
     * go back to the same menu; the cart page's form goes back to the cart (007, research.md R3).
     */
    @PostMapping("/update")
    public ModelAndView update(@RequestParam(name = "dishId", required = false) String dishId,
            @RequestParam(name = "quantity", required = false) String quantity,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category, HttpSession session,
            RedirectAttributes redirect) {
        long id = parseDishId(dishId);
        CartResult result = cartService.setQuantity(cartOf(session), id, quantity);
        flashIfRefused(result, redirect);
        return backTo(returnTo, q, category);
    }

    @PostMapping(path = "/update", headers = FETCH_HEADER, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<CartActionResponse> updateInBackground(
            @RequestParam(name = "dishId", required = false) String dishId,
            @RequestParam(name = "quantity", required = false) String quantity, HttpSession session) {
        long id = parseDishId(dishId);
        Cart cart = cartOf(session);
        CartResult result = cartService.setQuantity(cart, id, quantity);
        return answer(cart, id, result, false);
    }

    /** Without JavaScript: removes the dish, then goes back like {@link #update}. */
    @PostMapping("/remove")
    public ModelAndView remove(@RequestParam(name = "dishId", required = false) String dishId,
            @RequestParam(name = "returnTo", required = false) String returnTo,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "category", required = false) String category, HttpSession session) {
        cartService.remove(cartOf(session), parseDishId(dishId));
        return backTo(returnTo, q, category);
    }

    /**
     * Where a plain form goes after a change. Only the exact value {@code menu} goes back to the
     * menu, with the same checked search and category and 303, never an {@code #anchor}. Anything
     * else goes to the cart page as before, so the value can never send the visitor elsewhere.
     */
    private ModelAndView backTo(String returnTo, String q, String category) {
        if (RETURN_TO_MENU.equals(returnTo)) {
            return new ModelAndView(seeOther(menuAddress(menuService.filter(q, category))));
        }
        return new ModelAndView("redirect:/cart");
    }

    @PostMapping(path = "/remove", headers = FETCH_HEADER, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<CartActionResponse> removeInBackground(
            @RequestParam(name = "dishId", required = false) String dishId, HttpSession session) {
        long id = parseDishId(dishId);
        Cart cart = cartOf(session);
        CartResult result = cartService.remove(cart, id);
        return answer(cart, id, result, false);
    }

    /**
     * Builds the JSON answer from the cart as it is now. A refusal answers 422 with the exact F2
     * message; the cart is unchanged because {@link CartService} refused the change.
     */
    private ResponseEntity<CartActionResponse> answer(Cart cart, long dishId, CartResult result, boolean added) {
        CartView view = cartService.view(cart);
        CartLineView line = view.lines().stream().filter(l -> l.dishId() == dishId).findFirst().orElse(null);
        String confirmation = result.ok() && added && line != null ? UserMessages.addedToCart(line.name()) : null;
        CartActionResponse body = new CartActionResponse(
                result.ok(),
                result.ok() ? null : result.message(),
                confirmation,
                dishId,
                CartActionResponse.Summary.of(cartService.summary(cart)),
                CartActionResponse.Line.of(line),
                view.empty());
        return ResponseEntity.status(result.ok() ? HttpStatus.OK : HttpStatus.UNPROCESSABLE_CONTENT).body(body);
    }

    /** The visitor's cart, without creating a session when there is none yet. */
    public static Cart existingCart(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object cart = session == null ? null : session.getAttribute(SESSION_CART);
        return cart instanceof Cart existing ? existing : new Cart();
    }

    /** The visitor's cart in this session, created when there is none yet. */
    public static Cart cartOf(HttpSession session) {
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
