package com.freshbite.config;

import java.io.IOException;
import java.util.Locale;

import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import org.springframework.web.multipart.MaxUploadSizeExceededException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Answers a too-big upload with 413 before anything reads it (specs/008 research.md R6). It runs
 * before Spring Security: the CSRF check reads {@code _csrf} from the multipart body, so without this
 * filter a request over the 21 MB limit would fail there and show the 403 page. The 413 page
 * ({@code error/413.html}) says "The photo must be 10 MB or smaller." Only the declared
 * {@code Content-Length} of a multipart request is looked at; nothing is stored.
 */
@Component
public class UploadSizeFilter extends OncePerRequestFilter implements Ordered {

    /** 21 MB, the same as {@code spring.servlet.multipart.max-request-size}. */
    static final long MAX_REQUEST_BYTES = 21L * 1024 * 1024;

    /** Before Spring Security's filter chain (order -100). */
    static final int ORDER = -110;

    @Override
    public int getOrder() {
        return ORDER;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String type = request.getContentType();
        boolean multipart = type != null && type.toLowerCase(Locale.ROOT).startsWith("multipart/");
        if (multipart && request.getContentLengthLong() > MAX_REQUEST_BYTES) {
            // Marks the request so the error page's own dispatch does not try to read the upload
            // again (Spring skips multipart parsing when the error is a multipart error); otherwise
            // the 413 answer would have an empty body instead of the "Photo too large" page.
            request.setAttribute(RequestDispatcher.ERROR_EXCEPTION, new MaxUploadSizeExceededException(MAX_REQUEST_BYTES));
            response.sendError(HttpStatus.CONTENT_TOO_LARGE.value());
            return;
        }
        chain.doFilter(request, response);
    }
}
