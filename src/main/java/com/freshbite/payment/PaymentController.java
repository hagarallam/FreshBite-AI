package com.freshbite.payment;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.cart.CartController;
import com.freshbite.cart.CartService;
import com.freshbite.common.UserMessages;

import jakarta.servlet.http.HttpSession;

/**
 * Where the payment provider sends the customer back (contracts/ui-routes.md "GET /payment/return",
 * "GET /payment/cancel"). The addresses can be typed by anyone, so they decide nothing by
 * themselves: {@link PaymentService} asks the provider (R-6, FR-025).
 */
@Controller
public class PaymentController {

    static final String FLASH_MESSAGE = "paymentMessage";
    static final String FLASH_PREFILL = "prefill";

    private final PaymentService paymentService;
    private final CartService cartService;

    public PaymentController(PaymentService paymentService, CartService cartService) {
        this.paymentService = paymentService;
        this.cartService = cartService;
    }

    @GetMapping("/payment/return")
    public Object paymentReturn(@RequestParam(name = "session_id", required = false) String sessionId,
            HttpSession session, RedirectAttributes flash, Model model) {
        PaymentService.ReturnResult result = paymentService.confirmReturn(sessionId);
        return switch (result.outcome()) {
            case PAID -> {
                if (PendingCardOrder.is(session, result.publicId())) {
                    PendingCardOrder.clear(session);
                }
                yield seeOther("/orders/" + result.publicId());
            }
            case NOT_PAID -> {
                if (PendingCardOrder.is(session, result.publicId())) {
                    flash.addFlashAttribute(FLASH_MESSAGE, UserMessages.PAYMENT_NOT_CONFIRMED);
                    yield seeOther("/orders/" + result.publicId());
                }
                yield notConfirmed(model);   // another browser: no redirect, no order data
            }
            case UNKNOWN -> notConfirmed(model);
        };
    }

    @GetMapping("/payment/cancel")
    public ModelAndView paymentCancel(@RequestParam(name = "order", required = false) String publicId,
            HttpSession session, RedirectAttributes flash) {
        PaymentService.CancelResult result = paymentService.cancelByCustomer(publicId);
        boolean mine = PendingCardOrder.is(session, result.publicId());
        if (result.outcome() != PaymentService.CancelOutcome.CANCELLED) {
            if (mine && result.outcome() != PaymentService.CancelOutcome.UNAVAILABLE) {
                PendingCardOrder.clear(session);
            }
            return seeOther("/orders/" + result.publicId());
        }
        if (mine) {
            cartService.refill(CartController.cartOf(session), result.lines());
            flash.addFlashAttribute(FLASH_PREFILL, result.prefill());
            PendingCardOrder.clear(session);
        }
        flash.addFlashAttribute(FLASH_MESSAGE, UserMessages.PAYMENT_FAILED);
        return seeOther("/checkout");
    }

    /** The "payment not confirmed" page: 200, the F4 message, no order data (FR-025). */
    static String notConfirmed(Model model) {
        model.addAttribute("noIndex", true);
        return "payment/not-confirmed";
    }

    /** 303 See Other, never to an {@code #anchor} (UI-9). */
    static ModelAndView seeOther(String url) {
        RedirectView redirect = new RedirectView(url, true);
        redirect.setStatusCode(HttpStatus.SEE_OTHER);
        redirect.setExposeModelAttributes(false);
        return new ModelAndView(redirect);
    }
}
