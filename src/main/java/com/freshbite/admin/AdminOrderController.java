package com.freshbite.admin;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.View;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.common.OrderNotFoundException;
import com.freshbite.common.UserMessages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The staff order pages (F5 US2, US3; contracts/admin-routes.md). This class only translates HTTP:
 * the rules live in {@link AdminOrderService}. Each change answers in two ways: a background
 * request ({@code X-Requested-With: fetch}) gets JSON; a plain form post ends in 303 to a page
 * built on the server, never to an {@code #anchor}.
 */
@Controller
public class AdminOrderController {

    static final String FLASH_ERROR = "staffError";
    private static final String FETCH = "X-Requested-With=fetch";
    private static final Pattern PAGE = Pattern.compile("[0-9]{1,9}");

    private final AdminOrderService service;

    public AdminOrderController(AdminOrderService service) {
        this.service = service;
    }

    // ---------- reading (US2) ----------

    @GetMapping("/admin/orders")
    public String list(@RequestParam(name = "page", required = false) String page, Model model) {
        model.addAttribute("staffPageData", service.list(page));
        model.addAttribute("newOrdersNotice", UserMessages.NEW_ORDERS_NOTICE);
        return "admin/orders";
    }

    /** The 30-second new-orders check (FR-012a-c): a count compare, never personal data. */
    @GetMapping(path = "/admin/orders/check", headers = FETCH)
    @ResponseBody
    public Map<String, Boolean> check(@RequestParam(name = "seen", required = false) String seen) {
        long seenCount = seen != null && PAGE.matcher(seen).matches() ? Long.parseLong(seen) : 0;
        return Map.of("newOrders", service.countListed() > seenCount);
    }

    @GetMapping("/admin/orders/{orderNumber}")
    public String details(@PathVariable String orderNumber, Model model) {
        model.addAttribute("order", service.details(orderNumber));
        return "admin/order";
    }

    // ---------- changing (US3) ----------

    @PostMapping(path = "/admin/orders/{orderNumber}/status", headers = FETCH)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> advanceByFetch(@PathVariable String orderNumber,
            @RequestParam(name = "target", required = false) String target) {
        return json(service.advance(orderNumber, target));
    }

    @PostMapping("/admin/orders/{orderNumber}/status")
    public View advance(@PathVariable String orderNumber,
            @RequestParam(name = "target", required = false) String target,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "page", required = false) String page, RedirectAttributes flash) {
        return back(service.advance(orderNumber, target), orderNumber, from, page, flash);
    }

    /** The cancel question page, for staff without JavaScript (research.md R11). Changes nothing. */
    @GetMapping("/admin/orders/{orderNumber}/cancel")
    public Object cancelQuestion(@PathVariable String orderNumber,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "page", required = false) String page, Model model, RedirectAttributes flash) {
        StaffOrderRow row = service.find(orderNumber);
        if (!row.canCancel()) {
            flash.addFlashAttribute(FLASH_ERROR, UserMessages.STATUS_CHANGE_NOT_ALLOWED);
            return seeOther(backUrl(orderNumber, from, page));
        }
        model.addAttribute("row", row);
        model.addAttribute("from", isDetail(from) ? "detail" : "list");
        model.addAttribute("page", isDetail(from) ? null : String.valueOf(pageNumber(from, page)));
        model.addAttribute("backUrl", backUrl(orderNumber, from, page));
        return "admin/cancel";
    }

    @PostMapping(path = "/admin/orders/{orderNumber}/cancel", headers = FETCH)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> cancelByFetch(@PathVariable String orderNumber) {
        return json(service.cancel(orderNumber));
    }

    @PostMapping("/admin/orders/{orderNumber}/cancel")
    public View cancel(@PathVariable String orderNumber,
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "page", required = false) String page, RedirectAttributes flash) {
        return back(service.cancel(orderNumber), orderNumber, from, page, flash);
    }

    /** "Order not found." with 404: JSON for a background request, the friendly page otherwise. */
    @ExceptionHandler(OrderNotFoundException.class)
    public Object orderNotFound(HttpServletRequest request, HttpServletResponse response) {
        if ("fetch".equals(request.getHeader("X-Requested-With"))) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", false);
            body.put("message", UserMessages.ORDER_NOT_FOUND);
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
        }
        response.setStatus(HttpStatus.NOT_FOUND.value());
        return "order/not-found";
    }

    // ---------- helpers ----------

    private static ResponseEntity<Map<String, Object>> json(StatusChangeResult result) {
        StaffOrderRow row = result.row();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", result instanceof StatusChangeResult.Changed);
        if (result instanceof StatusChangeResult.Refused refused) {
            body.put("message", refused.message());
        }
        body.put("orderNumber", row.orderNumber());
        body.put("status", row.status());
        body.put("statusClass", row.statusClass());
        body.put("next", row.nextTarget() == null ? null
                : Map.of("target", row.nextTarget(), "label", row.nextLabel()));
        body.put("canCancel", row.canCancel());
        HttpStatus status = result instanceof StatusChangeResult.Changed ? HttpStatus.OK : HttpStatus.CONFLICT;
        return ResponseEntity.status(status).body(body);
    }

    private static View back(StatusChangeResult result, String orderNumber, String from, String page,
            RedirectAttributes flash) {
        if (result instanceof StatusChangeResult.Refused refused) {
            flash.addFlashAttribute(FLASH_ERROR, refused.message());
        }
        return seeOther(backUrl(orderNumber, from, page));
    }

    /** Built on the server from known values only: the list page N or the order's own page. */
    private static String backUrl(String orderNumber, String from, String page) {
        if (isDetail(from)) {
            return "/admin/orders/" + orderNumber;
        }
        return "/admin/orders?page=" + pageNumber(from, page);
    }

    private static boolean isDetail(String from) {
        return "detail".equals(from);
    }

    /** The list page to go back to; an unknown {@code from} goes back to page 1. */
    private static int pageNumber(String from, String page) {
        if (!"list".equals(from)) {
            return 1;
        }
        return AdminOrderService.parsePage(page);
    }

    private static RedirectView seeOther(String url) {
        RedirectView view = new RedirectView(url, true);
        view.setStatusCode(HttpStatus.SEE_OTHER);
        view.setExposeModelAttributes(false);
        return view;
    }
}
