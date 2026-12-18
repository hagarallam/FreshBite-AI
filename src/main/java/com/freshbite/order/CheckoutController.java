package com.freshbite.order;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.cart.Cart;
import com.freshbite.cart.CartController;
import com.freshbite.cart.CartService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * The checkout page and "Place order" (contracts/ui-routes.md "GET /checkout", "POST /checkout").
 * This class only translates HTTP; the rules are in {@link CheckoutService} and {@link OrderService}.
 *
 * <p>Two ways in, same rules: static/js/checkout.js sends the form in the background with
 * {@code X-Requested-With: fetch} and gets {@link CheckoutResponse} JSON; without JavaScript the
 * form posts normally. A placed order always ends with 303 See Other (Post/Redirect/Get), never
 * an {@code #anchor}; a refused form is shown again with what the visitor typed.
 */
@Controller
@RequestMapping("/checkout")
public class CheckoutController {

    static final String FETCH_HEADER = "X-Requested-With=fetch";
    static final String PAGE_SCRIPT = "/js/checkout.js";

    private final OrderService orderService;
    private final CartService cartService;

    public CheckoutController(OrderService orderService, CartService cartService) {
        this.orderService = orderService;
        this.cartService = cartService;
    }

    /** Only these fields are read from the form (FR-013). */
    @InitBinder("checkoutForm")
    void allowedFields(WebDataBinder binder) {
        binder.setAllowedFields("name", "mobile", "address", "paymentMethod", "checkoutToken");
    }

    @GetMapping
    public String checkout(HttpServletRequest request, Model model) {
        // "Cash on delivery" is chosen until the visitor picks another method.
        CheckoutForm form = new CheckoutForm(null, null, null, PaymentMethod.CASH.name());
        return page(CartController.existingCart(request), form, CheckoutErrors.none(),
                request.getSession(), model);
    }

    @PostMapping
    public Object placeOrder(@ModelAttribute("checkoutForm") CheckoutForm form, HttpSession session, Model model)
            throws InterruptedException {
        CheckoutTokens tokens = CheckoutTokens.of(session);
        String token = form.getCheckoutToken();
        CheckoutTokens.Claim claim = tokens.claim(token);
        if (claim.state() == CheckoutTokens.State.ALREADY_USED) {
            return seeOther(claim.redirect());
        }
        Cart cart = CartController.cartOf(session);
        if (claim.state() == CheckoutTokens.State.UNKNOWN) {
            // An old or edited form: show the page again with the cart as it is now; nothing is created.
            return page(cart, form, CheckoutErrors.none(), session, model);
        }
        PlaceOrderResult result;
        try {
            result = orderService.placeOrder(cart, form);
        } catch (RuntimeException e) {
            tokens.release(token);
            throw e;
        }
        return switch (result) {
            case PlaceOrderResult.Placed placed -> {
                tokens.used(token, placed.redirect());
                yield seeOther(placed.redirect());
            }
            case PlaceOrderResult.Refused refused -> {
                tokens.release(token);
                model.addAttribute("checkoutToken", token);
                yield pageWithToken(cart, form, refused.errors(), model);
            }
        };
    }

    @PostMapping(headers = FETCH_HEADER, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<CheckoutResponse> placeOrderInBackground(@ModelAttribute("checkoutForm") CheckoutForm form,
            HttpSession session) throws InterruptedException {
        CheckoutTokens tokens = CheckoutTokens.of(session);
        String token = form.getCheckoutToken();
        CheckoutTokens.Claim claim = tokens.claim(token);
        if (claim.state() == CheckoutTokens.State.ALREADY_USED) {
            return ResponseEntity.ok(CheckoutResponse.placed(claim.redirect()));
        }
        if (claim.state() == CheckoutTokens.State.UNKNOWN) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(CheckoutResponse.reload());
        }
        Cart cart = CartController.cartOf(session);
        PlaceOrderResult result;
        try {
            result = orderService.placeOrder(cart, form);
        } catch (RuntimeException e) {
            tokens.release(token);
            throw e;
        }
        return switch (result) {
            case PlaceOrderResult.Placed placed -> {
                tokens.used(token, placed.redirect());
                yield ResponseEntity.ok(CheckoutResponse.placed(placed.redirect()));
            }
            case PlaceOrderResult.Refused refused -> {
                tokens.release(token);
                yield ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                        .body(CheckoutResponse.refused(refused.errors(), cartService.summary(cart)));
            }
        };
    }

    private String page(Cart cart, CheckoutForm form, CheckoutErrors errors, HttpSession session, Model model) {
        model.addAttribute("checkoutToken", CheckoutTokens.of(session).issue());
        return pageWithToken(cart, form, errors, model);
    }

    private String pageWithToken(Cart cart, CheckoutForm form, CheckoutErrors errors, Model model) {
        model.addAttribute("cartView", cartService.view(cart));
        model.addAttribute("checkoutForm", form);
        model.addAttribute("errors", errors);
        model.addAttribute("pageScript", PAGE_SCRIPT);
        return "checkout";
    }

    /** 303 See Other: the browser loads the next page with GET, so a reload never posts again. */
    static ModelAndView seeOther(String url) {
        RedirectView redirect = new RedirectView(url, true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        redirect.setExposeModelAttributes(false);
        return new ModelAndView(redirect);
    }
}
