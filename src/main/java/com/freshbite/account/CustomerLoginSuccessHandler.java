package com.freshbite.account;

import java.net.URI;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;

import com.freshbite.common.SafeReturnPath;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * After a correct customer login, 303 to (research.md R7): the account page first asked for (only
 * its path and query, so it can never leave this site), else the allowed {@code from} page, else
 * the menu.
 */
public class CustomerLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final RequestCache requestCache;

    public CustomerLoginSuccessHandler(RequestCache requestCache) {
        this.requestCache = requestCache;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) {
        String target = request.getContextPath() + SafeReturnPath.of(request.getParameter("from"));
        SavedRequest saved = requestCache.getRequest(request, response);
        if (saved != null) {
            requestCache.removeRequest(request, response);
            URI uri = URI.create(saved.getRedirectUrl());
            target = uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        }
        response.setStatus(HttpStatus.SEE_OTHER.value());
        response.setHeader("Location", target);
    }
}
