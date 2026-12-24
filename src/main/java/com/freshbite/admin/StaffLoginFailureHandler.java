package com.freshbite.admin;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import com.freshbite.common.UserMessages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * After a refused staff login: the exact message and the typed username (never the password) are
 * kept in the session for the next view of the login page, and the browser is sent back to it with
 * 303 (F5 FR-005, FR-006; research.md R2). A wrong username and a wrong password give the same
 * message. Each refusal replaces the one before, so the page always shows the latest answer.
 */
@Component
public class StaffLoginFailureHandler implements AuthenticationFailureHandler {

    static final String SESSION_ERROR = "staffLoginError";
    static final String SESSION_USERNAME = "staffLoginUsername";
    private static final int MAX_KEPT_USERNAME = 80;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        HttpSession session = request.getSession();
        session.setAttribute(SESSION_ERROR, exception instanceof LockedException
                ? UserMessages.STAFF_LOGIN_LOCKED
                : UserMessages.STAFF_LOGIN_WRONG);
        String username = request.getParameter("username");
        String kept = username == null ? "" : username.strip();
        session.setAttribute(SESSION_USERNAME,
                kept.length() > MAX_KEPT_USERNAME ? kept.substring(0, MAX_KEPT_USERNAME) : kept);

        response.setStatus(HttpStatus.SEE_OTHER.value());
        response.setHeader("Location", request.getContextPath() + "/admin/login");
    }
}
