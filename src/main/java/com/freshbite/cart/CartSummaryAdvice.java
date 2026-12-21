package com.freshbite.cart;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Adds the header cart summary ("Cart: 3 items · 160.00 AED") to every page (FR-012). It reads the
 * session cart without creating a session (research.md R8).
 */
@ControllerAdvice
public class CartSummaryAdvice {

    private final CartService cartService;

    public CartSummaryAdvice(CartService cartService) {
        this.cartService = cartService;
    }

    @ModelAttribute("cartSummary")
    public CartSummary cartSummary(HttpServletRequest request) {
        if (request.getDispatcherType() == DispatcherType.ERROR) {
            // Error pages show no summary, so a failing database can never break the error page.
            return null;
        }
        return cartService.summary(CartController.existingCart(request));
    }
}
