package com.freshbite.common;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * A request named a dish id that is missing, not a number or does not exist. This only happens
 * when a request is edited by hand, so the visitor gets the friendly 404 page (research.md R5).
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class DishNotFoundException extends RuntimeException {

    public DishNotFoundException() {
        super("Dish not found");
    }
}
