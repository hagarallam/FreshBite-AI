package com.freshbite.order;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * The order confirmation page, addressed by the order's id ("GET /orders/{id}", e.g. /orders/7).
 * Unknown and malformed ids get the same "Order not found." page with 404.
 */
@Controller
public class OrderPageController {

    private final OrderService orderService;

    public OrderPageController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/orders/{id}")
    public String order(@PathVariable("id") String id, Model model) {
        model.addAttribute("order", orderService.view(id));
        model.addAttribute("noIndex", true);
        return "order/confirmation";
    }
}
