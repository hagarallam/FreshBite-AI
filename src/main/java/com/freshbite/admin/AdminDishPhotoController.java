package com.freshbite.admin;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.common.DishNotFoundException;
import com.freshbite.photo.PhotoStorageException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Uploading and removing a dish photo from the Dishes page (specs/008 contracts/admin-dish-routes.md
 * "Upload or replace a photo" and "Remove a photo"). Like {@link AdminDishController}: a background
 * request (header {@code X-Requested-With: fetch}) gets JSON; a plain form gets a 303 back to Dishes
 * with a one-time message. Only the {@code photo} part is read; the rules live in
 * {@link AdminMenuService}.
 */
@Controller
public class AdminDishPhotoController {

    private static final String FETCH = "X-Requested-With=fetch";
    private static final Pattern DISH_ID = Pattern.compile("[0-9]{1,18}");

    private final AdminMenuService service;

    public AdminDishPhotoController(AdminMenuService service) {
        this.service = service;
    }

    @PostMapping(path = "/admin/dishes/{dishId}/photo", headers = FETCH)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> uploadByFetch(@PathVariable String dishId,
            @RequestParam(name = "photo", required = false) MultipartFile photo) {
        PhotoChangeResult result = service.uploadPhoto(id(dishId), photo);
        if (!result.ok()) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("ok", false);
            body.put("dishId", result.dishId());
            body.put("fieldErrors", Map.of("photo", result.error()));
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(body);
        }
        return ResponseEntity.ok(json(result));
    }

    @PostMapping("/admin/dishes/{dishId}/photo")
    public Object upload(@PathVariable String dishId,
            @RequestParam(name = "photo", required = false) MultipartFile photo, Model model,
            RedirectAttributes flash) {
        PhotoChangeResult result = service.uploadPhoto(id(dishId), photo);
        if (!result.ok()) {
            model.addAttribute("dishCategories", service.dishesByCategory(result));
            return "admin/dishes";
        }
        flash.addFlashAttribute(NewDishController.FLASH_NOTICE, result.message());
        return backToDishes();
    }

    @GetMapping("/admin/dishes/{dishId}/photo/remove")
    public Object question(@PathVariable String dishId, Model model) {
        long id = id(dishId);
        Optional<String> question = service.removePhotoQuestion(id);
        if (question.isEmpty()) {
            return backToDishes();
        }
        model.addAttribute("dishId", id);
        model.addAttribute("question", question.get());
        return "admin/photo-remove";
    }

    @PostMapping(path = "/admin/dishes/{dishId}/photo/remove", headers = FETCH)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> removeByFetch(@PathVariable String dishId) {
        return ResponseEntity.ok(json(service.removePhoto(id(dishId))));
    }

    @PostMapping("/admin/dishes/{dishId}/photo/remove")
    public RedirectView remove(@PathVariable String dishId, RedirectAttributes flash) {
        PhotoChangeResult result = service.removePhoto(id(dishId));
        if (result.message() != null) {
            flash.addFlashAttribute(NewDishController.FLASH_NOTICE, result.message());
        }
        return backToDishes();
    }

    @ExceptionHandler(DishNotFoundException.class)
    public ResponseEntity<Map<String, Object>> unknownDish(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        return refuse(request, response, HttpStatus.NOT_FOUND);
    }

    /** The folder can't be written: a server error with no details (SEC-7); the old photo stays. */
    @ExceptionHandler(PhotoStorageException.class)
    public ResponseEntity<Map<String, Object>> storageFailed(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        return refuse(request, response, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private static Map<String, Object> json(PhotoChangeResult result) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ok", true);
        body.put("dishId", result.dishId());
        body.put("photoUrl", result.photoUrl());
        body.put("hasUploadedPhoto", result.hasUploadedPhoto());
        if (result.message() != null) {
            body.put("message", result.message());
        }
        return body;
    }

    private static RedirectView backToDishes() {
        RedirectView view = new RedirectView("/admin/dishes", true);
        view.setStatusCode(HttpStatus.SEE_OTHER);
        view.setExposeModelAttributes(false);
        return view;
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
