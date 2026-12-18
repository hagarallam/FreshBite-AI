package com.freshbite.order;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * The confirmation page behind the private link (contracts/ui-routes.md "GET /orders/{publicId}").
 * Unknown and malformed links get the same "Order not found." page with 404.
 */
@Controller
public class OrderPageController {

    private final OrderService orderService;

    public OrderPageController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/orders/{publicId}")
    public String order(@PathVariable("publicId") String publicId, Model model) {
        model.addAttribute("order", orderService.view(publicId));
        model.addAttribute("noIndex", true);
        return "order/confirmation";
    }
}
