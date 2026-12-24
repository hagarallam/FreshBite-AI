package com.freshbite.admin;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * A "visible" value other than VISIBLE or HIDDEN. The page always sends one of them, so only an
 * edited request gets here: 400 and nothing saved.
 */
@ResponseStatus(HttpStatus.BAD_REQUEST)
public class InvalidVisibilityException extends RuntimeException {

    public InvalidVisibilityException() {
        super("Unknown visibility");
    }
}
