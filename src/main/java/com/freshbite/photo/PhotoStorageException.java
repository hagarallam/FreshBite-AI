package com.freshbite.photo;

/**
 * A photo file could not be written or deleted (the folder is full, read-only or gone). The page
 * shows the friendly server-error answer; the message and the cause go only to the log.
 */
public class PhotoStorageException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public PhotoStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
