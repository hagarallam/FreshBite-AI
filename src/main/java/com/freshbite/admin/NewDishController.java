package com.freshbite.admin;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

import com.freshbite.common.UserMessages;
import com.freshbite.menu.Category;
import com.freshbite.menu.Portion;
import com.freshbite.photo.PhotoStorageException;

import jakarta.servlet.http.HttpServletResponse;

/**
 * The add-dish page (specs/008 contracts/admin-dish-routes.md "Add a dish"). A plain form post, with
 * or without JavaScript. Only the contract's fields are read; the rules live in {@link AdminMenuService}.
 */
@Controller
public class NewDishController {

    /** Flash attribute shown in the status box at the top of Dishes. */
    static final String FLASH_NOTICE = "staffNotice";

    /** One choice in a select: the value sent and the words shown. */
    public record Option(String value, String label) {
    }

    private static final List<Option> CATEGORIES = Arrays.stream(Category.values())
            .map(category -> new Option(category.name(), category.displayName()))
            .toList();

    private static final List<Option> PORTIONS = Arrays.stream(Portion.values())
            .map(portion -> new Option(portion.name(), capitalised(portion.unit())))
            .toList();

    private final AdminMenuService service;

    public NewDishController(AdminMenuService service) {
        this.service = service;
    }

    @GetMapping("/admin/dishes/new")
    public String form(Model model) {
        return show(NewDishForm.empty(), model);
    }

    @PostMapping("/admin/dishes/new")
    public Object add(@RequestParam(name = "name", required = false) String name,
            @RequestParam(name = "description", required = false) String description,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "portion", required = false) String portion,
            @RequestParam(name = "price", required = false) String price,
            @RequestParam(name = "stock", required = false) String stock,
            @RequestParam(name = "visible", required = false) String visible,
            @RequestParam(name = "photo", required = false) MultipartFile photo,
            Model model, RedirectAttributes flash) {
        NewDishForm form = new NewDishForm(name, description, category, portion, price, stock, visible);
        AddDishResult result = service.add(form, photo);
        if (result instanceof AddDishResult.Added added) {
            flash.addFlashAttribute(FLASH_NOTICE, UserMessages.dishAdded(added.name()));
            RedirectView view = new RedirectView("/admin/dishes", true);
            view.setStatusCode(HttpStatus.SEE_OTHER);
            view.setExposeModelAttributes(false);
            return view;
        }
        return show(((AddDishResult.Invalid) result).form(), model);
    }

    /**
     * The photo folder can't be written: the dish was not saved (the transaction rolled back) and
     * the friendly "Something went wrong" page is shown, with no details (SEC-7).
     */
    @ExceptionHandler(PhotoStorageException.class)
    public void storageFailed(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.INTERNAL_SERVER_ERROR.value());
    }

    private static String show(NewDishForm form, Model model) {
        model.addAttribute("dishForm", form);
        model.addAttribute("categoryOptions", CATEGORIES);
        model.addAttribute("portionOptions", PORTIONS);
        return "admin/dish-new";
    }

    private static String capitalised(String word) {
        return word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1);
    }
}
