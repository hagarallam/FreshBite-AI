package com.freshbite.order;

import java.util.Optional;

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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.account.AccountService;
import com.freshbite.account.AccountView;
import com.freshbite.account.CustomerPrincipal;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartController;
import com.freshbite.cart.CartService;
import com.freshbite.common.OrderNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.payment.PaymentGateway;
import com.freshbite.payment.PaymentService;
import com.freshbite.payment.PendingCardOrder;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * The checkout page and "Place order" (contracts/ui-routes.md "GET /checkout", "POST /checkout").
 * This class only translates HTTP; the rules are in {@link CheckoutService} and {@link OrderService}.
 * Only a logged-in customer gets here (US4, C-4): SecurityConfig sends visitors to the login page,
 * and {@link OrderService} refuses an order without an account as a second check.
 *
 * <p>Two ways in, same rules: static/js/checkout.js sends the form in the background with
 * {@code X-Requested-With: fetch} and gets {@link CheckoutResponse} JSON; without JavaScript the
 * form posts normally. A placed order always ends with 303 See Other (Post/Redirect/Get), never
 * an {@code #anchor}; a refused form is shown again with what the visitor typed.
 *
 * <p>Card (F4): a placed card order goes to the provider's page and is remembered in the session
 * ({@link PendingCardOrder}). Coming back to this page with the browser's Back button while it is
 * still unpaid counts as giving up the payment, the same as "Cancel" on the provider's page.
 */
@Controller
@RequestMapping("/checkout")
public class CheckoutController {

    static final String FETCH_HEADER = "X-Requested-With=fetch";
    static final String PAGE_SCRIPT = "/js/checkout.js";
    /** Where a visitor goes to log in; the login page then comes back to checkout (US4). */
    public static final String LOGIN_FOR_CHECKOUT = "/login?from=/checkout";

    static final String CARD_HINT_STRIPE = "Pay securely on Stripe's page.";
    static final String CARD_HINT_PRACTICE = "Practice payment page (no real card).";

    private final OrderService orderService;
    private final CartService cartService;
    private final PaymentService paymentService;
    private final PaymentGateway gateway;
    private final AccountService accountService;

    public CheckoutController(OrderService orderService, CartService cartService, PaymentService paymentService,
            PaymentGateway gateway, AccountService accountService) {
        this.accountService = accountService;
        this.orderService = orderService;
        this.cartService = cartService;
        this.paymentService = paymentService;
        this.gateway = gateway;
    }

    /** Only these fields are read from the form (FR-013); a name or mobile sent is never read (C-5). */
    @InitBinder("checkoutForm")
    void allowedFields(WebDataBinder binder) {
        binder.setAllowedFields("address", "paymentMethod", "saveAddress", "checkoutToken");
    }

    @GetMapping
    public Object checkout(HttpServletRequest request, Model model) {
        HttpSession session = request.getSession();
        PaymentService.Prefill prefill = model.getAttribute("prefill") instanceof PaymentService.Prefill p ? p : null;
        Long pending = PendingCardOrder.of(session);
        if (pending != null) {
            // Back from the provider's page without paying (research.md R9).
            PaymentService.CancelResult result = cancelPending(pending, session);
            if (result != null && result.outcome() == PaymentService.CancelOutcome.PAID) {
                return seeOther("/orders/" + result.orderId());
            }
            if (result != null && result.outcome() == PaymentService.CancelOutcome.CANCELLED) {
                cartService.refill(CartController.cartOf(session), result.lines());
                prefill = result.prefill();
                model.addAttribute("paymentMessage", UserMessages.PAYMENT_FAILED);
            }
        }
        // "Cash on delivery" is chosen until the customer picks another method. A failed payment's
        // address wins; otherwise the account's default address is filled in. Without a default
        // address, "Save as my default address" starts ticked (US5, research.md R4).
        Optional<AccountView> account = accountService.view(CustomerPrincipal.currentId());
        String address = prefill != null ? prefill.address()
                : account.map(AccountView::defaultAddress).orElse(null);
        CheckoutForm form = new CheckoutForm(address, PaymentMethod.CASH.name(), noDefaultAddress(account));
        return page(CartController.existingCart(request), form, CheckoutErrors.none(), session, model);
    }

    /** Settles this session's unpaid card order; null when there is nothing to settle any more. */
    private PaymentService.CancelResult cancelPending(Long orderId, HttpSession session) {
        PendingCardOrder.clear(session);
        try {
            return paymentService.cancelByCustomer(String.valueOf(orderId));
        } catch (OrderNotFoundException e) {
            return null;   // removed meanwhile: nothing to give back
        }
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
            result = orderService.placeOrder(cart, form, baseUrl(), CustomerPrincipal.currentId());
        } catch (RuntimeException e) {
            tokens.release(token);
            throw e;
        }
        return switch (result) {
            case PlaceOrderResult.Placed placed -> {
                remember(placed, session);
                tokens.used(token, placed.redirect());
                yield seeOther(placed.redirect());
            }
            case PlaceOrderResult.Refused refused -> {
                tokens.release(token);
                model.addAttribute("checkoutToken", token);
                yield pageWithToken(cart, form, refused.errors(), model);
            }
            case PlaceOrderResult.CardUnavailable unavailable -> {
                tokens.release(token);
                model.addAttribute("checkoutToken", token);
                CheckoutErrors errors = new CheckoutErrors();
                errors.form(unavailable.message());
                yield pageWithToken(cart, form, errors, model);
            }
            case PlaceOrderResult.LoginRequired loginRequired -> {
                // Only reached if the security rule above it was bypassed: same answer (US4, R3).
                tokens.release(token);
                yield seeOther(LOGIN_FOR_CHECKOUT);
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
            result = orderService.placeOrder(cart, form, baseUrl(), CustomerPrincipal.currentId());
        } catch (RuntimeException e) {
            tokens.release(token);
            throw e;
        }
        return switch (result) {
            case PlaceOrderResult.Placed placed -> {
                remember(placed, session);
                tokens.used(token, placed.redirect());
                yield ResponseEntity.ok(CheckoutResponse.placed(placed.redirect()));
            }
            case PlaceOrderResult.Refused refused -> {
                tokens.release(token);
                yield ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT)
                        .body(CheckoutResponse.refused(refused.errors(), cartService.summary(cart)));
            }
            case PlaceOrderResult.CardUnavailable unavailable -> {
                tokens.release(token);
                yield ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(CheckoutResponse.unavailable(unavailable.message()));
            }
            case PlaceOrderResult.LoginRequired loginRequired -> {
                // checkout.js answers 401 by opening the login page (US4, R3).
                tokens.release(token);
                yield ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
            }
        };
    }

    /** A card order waits for payment: this browser may get its cart back if the payment fails (FR-030). */
    private static void remember(PlaceOrderResult.Placed placed, HttpSession session) {
        if (placed.awaitingPayment()) {
            PendingCardOrder.set(session, placed.orderId());
        }
    }

    /** This site's address, for the provider's return and cancel links. */
    private static String baseUrl() {
        return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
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
        model.addAttribute("cardHint", gateway.practice() ? CARD_HINT_PRACTICE : CARD_HINT_STRIPE);
        // Name and mobile are shown from the account, never typed here (US5, C-5).
        Optional<AccountView> account = accountService.view(CustomerPrincipal.currentId());
        model.addAttribute("deliveringTo", account.orElse(null));
        model.addAttribute("showSaveAddress", noDefaultAddress(account));
        return "checkout";
    }

    /** True when the account has no default address yet: only then is the checkbox shown. */
    private static boolean noDefaultAddress(Optional<AccountView> account) {
        return account.map(view -> view.defaultAddress() == null || view.defaultAddress().isBlank()).orElse(false);
    }

    /** 303 See Other: the browser loads the next page with GET, so a reload never posts again. */
    static ModelAndView seeOther(String url) {
        RedirectView redirect = new RedirectView(url, true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        redirect.setExposeModelAttributes(false);
        return new ModelAndView(redirect);
    }
}
