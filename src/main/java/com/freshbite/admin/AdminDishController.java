package com.freshbite.admin;

import java.io.IOException;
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
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.common.DishNotFoundException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * The staff dishes page (F5 US4; contracts/admin-routes.md "Dishes"). Only {@code price},
 * {@code stock} and {@code visible} are read; the rules live in {@link AdminMenuService}.
 */
@Controller
public class AdminDishController {

    private static final String FETCH = "X-Requested-With=fetch";
    private static final Pattern DISH_ID = Pattern.compile("[0-9]{1,18}");

    private final AdminMenuService service;

    public AdminDishController(AdminMenuService service) {
        this.service = service;
    }

    @GetMapping("/admin/dishes")
    public String dishes(Model model) {
        model.addAttribute("dishCategories", service.dishesByCategory());
        return "admin/dishes";
    }

    @PostMapping(path = "/admin/dishes/{dishId}", headers = FETCH)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> saveByFetch(@PathVariable String dishId,
            @RequestParam(name = "price", required = false) String price,
            @RequestParam(name = "stock", required = false) String stock,
            @RequestParam(name = "visible", required = false) String visible) {
        DishUpdateResult result = service.update(id(dishId), price, stock, visible);
        Map<String, Object> body = new LinkedHashMap<>();
        if (result instanceof DishUpdateResult.Saved saved) {
            StaffDishView dish = saved.dish();
            body.put("ok", true);
            body.put("dishId", dish.id());
            body.put("priceText", dish.priceText());
            body.put("price", dish.price());
            body.put("stock", Integer.parseInt(dish.stock()));
            body.put("visible", dish.visible());
            body.put("soldOut", dish.soldOut());
            return ResponseEntity.ok(body);
        }
        DishUpdateResult.Invalid invalid = (DishUpdateResult.Invalid) result;
        body.put("ok", false);
        body.put("dishId", invalid.dishId());
        body.put("fieldErrors", invalid.fieldErrors());
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(body);
    }

    @PostMapping("/admin/dishes/{dishId}")
    public Object save(@PathVariable String dishId,
            @RequestParam(name = "price", required = false) String price,
            @RequestParam(name = "stock", required = false) String stock,
            @RequestParam(name = "visible", required = false) String visible, Model model) {
        DishUpdateResult result = service.update(id(dishId), price, stock, visible);
        if (result instanceof DishUpdateResult.Invalid invalid) {
            model.addAttribute("dishCategories", service.dishesByCategory(invalid));
            model.addAttribute("editedDishId", invalid.dishId());
            return "admin/dishes";
        }
        RedirectView view = new RedirectView("/admin/dishes", true);
        view.setStatusCode(HttpStatus.SEE_OTHER);
        view.setExposeModelAttributes(false);
        return view;
    }

    /** An edited visible value: 400, JSON for a background request, the friendly page otherwise. */
    @ExceptionHandler(InvalidVisibilityException.class)
    public ResponseEntity<Map<String, Object>> badVisibility(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        return refuse(request, response, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(DishNotFoundException.class)
    public ResponseEntity<Map<String, Object>> unknownDish(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        return refuse(request, response, HttpStatus.NOT_FOUND);
    }

    private static ResponseEntity<Map<String, Object>> refuse(HttpServletRequest request, HttpServletResponse response,
            HttpStatus status) throws IOException {
        if ("fetch".equals(request.getHeader("X-Requested-With"))) {
            return ResponseEntity.status(status).body(Map.of("ok", false));
        }
        response.sendError(status.value());
        return null;
    }

    private static long id(String text) {
        if (text == null || !DISH_ID.matcher(text).matches()) {
            throw new DishNotFoundException();
        }
        return Long.parseLong(text);
    }
}
