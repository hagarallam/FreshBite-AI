package com.freshbite.account;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import com.freshbite.common.SafeReturnPath;
import com.freshbite.common.UserMessages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * After a refused customer login: the exact message, the typed email (never the password) and the
 * page to go back to are kept in the session for the next view of the login page, then 303
 * {@code /login} (contracts/account-routes.md "POST /login"). A wrong password and an unknown email
 * get the same message.
 */
public class CustomerLoginFailureHandler implements AuthenticationFailureHandler {

    static final String SESSION_ERROR = "customerLoginError";
    static final String SESSION_EMAIL = "customerLoginEmail";
    static final String SESSION_FROM = "customerLoginFrom";

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        HttpSession session = request.getSession();
        session.setAttribute(SESSION_ERROR, exception instanceof LockedException
                ? UserMessages.CUSTOMER_LOGIN_LOCKED
                : UserMessages.CUSTOMER_LOGIN_WRONG);
        String email = request.getParameter("email");
        String kept = email == null ? "" : email.strip();
        session.setAttribute(SESSION_EMAIL,
                kept.length() > AccountFieldRules.EMAIL_MAX ? kept.substring(0, AccountFieldRules.EMAIL_MAX) : kept);
        session.setAttribute(SESSION_FROM, SafeReturnPath.of(request.getParameter("from")));

        response.setStatus(HttpStatus.SEE_OTHER.value());
        response.setHeader("Location", request.getContextPath() + "/login");
    }
}
