package com.freshbite.account;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import jakarta.servlet.http.HttpServletResponse;

/**
 * "My orders" (F7; contracts/account-routes.md "GET /account/orders"). Only a logged-in customer
 * gets here (SecurityConfig); the account id always comes from the session, never from the request.
 */
@Controller
@RequestMapping("/account/orders")
public class AccountOrderController {

    private final AccountOrderService accountOrders;

    public AccountOrderController(AccountOrderService accountOrders) {
        this.accountOrders = accountOrders;
    }

    @GetMapping
    public String list(@RequestParam(name = "page", required = false) String page, Model model,
            HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        model.addAttribute("ordersPage", accountOrders.list(currentId(), page));
        return "account/orders";
    }

    /**
     * One of the customer's own orders (contracts/account-routes.md "GET /account/orders/{orderNumber}").
     * Anything else gets the shared "Order not found." page with 404 (OrderNotFoundAdvice).
     */
    @GetMapping("/{orderNumber}")
    public String order(@PathVariable("orderNumber") String orderNumber, Model model, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        model.addAttribute("order", accountOrders.owned(currentId(), orderNumber));
        model.addAttribute("noIndex", true);
        return "account/order";
    }

    static long currentId() {
        Long id = CustomerPrincipal.currentId();
        if (id == null) {
            throw new IllegalStateException("Account pages need a logged-in customer");
        }
        return id;
    }
}
