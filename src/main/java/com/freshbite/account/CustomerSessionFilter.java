package com.freshbite.account;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.util.matcher.RequestHeaderRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import com.freshbite.common.SafeReturnPath;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Applies {@link CustomerSessionService#decide} to every request of a logged-in customer (research.md
 * R4, R5). It runs inside the site's security chain, just before the anonymous login is filled in, so
 * a session it ends is handled as a visitor's (a public page is shown, an account page goes to the
 * login). It holds no rules of its own. It also keeps account pages out of the browser's cache (R16).
 * Built in SecurityConfig, not a bean, so it is never registered a second time as a servlet filter.
 */
public class CustomerSessionFilter extends OncePerRequestFilter {

    /** Session attribute: the safe page to go on to after "Choose a new password". */
    static final String NEW_PASSWORD_TARGET = "customerNewPasswordTarget";

    private static final RequestMatcher FETCH = new RequestHeaderRequestMatcher("X-Requested-With", "fetch");

    private final CustomerSessionService sessions;
    private final SecurityContextHolderStrategy holder = SecurityContextHolder.getContextHolderStrategy();

    public CustomerSessionFilter(CustomerSessionService sessions) {
        this.sessions = sessions;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (isPrivatePage(request)) {
            response.setHeader("Cache-Control", "no-store");
        }
        Authentication login = holder.getContext().getAuthentication();
        if (login != null && login.getPrincipal() instanceof CustomerPrincipal principal) {
            boolean fetch = FETCH.matches(request);
            CustomerSessionService.CustomerRequest about = new CustomerSessionService.CustomerRequest(
                    fetch ? CustomerSessionService.RequestKind.FETCH : CustomerSessionService.RequestKind.PAGE,
                    request.getMethod(), path(request));
            switch (sessions.decide(principal, about)) {
                case END_AS_VISITOR -> endSession(request);
                case EXPIRED -> {
                    endSession(request);
                    if (fetch) {
                        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    } else {
                        seeOther(request, response, "/login");
                    }
                    return;
                }
                case GO_TO_NEW_PASSWORD -> {
                    if (fetch) {
                        response.setStatus(HttpServletResponse.SC_CONFLICT);
                        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                        response.getWriter().write("{\"redirect\":\"" + request.getContextPath()
                                + CustomerSessionService.NEW_PASSWORD_PATH + "\"}");
                    } else {
                        remember(request, about);
                        seeOther(request, response, CustomerSessionService.NEW_PASSWORD_PATH);
                    }
                    return;
                }
                case CONTINUE -> {
                    // the request goes on as this customer
                }
            }
        }
        chain.doFilter(request, response);
    }

    /** A plain GET of a safe page is where the customer goes on to after the new password (R5, R7). */
    private static void remember(HttpServletRequest request, CustomerSessionService.CustomerRequest about) {
        if ("GET".equals(about.method()) && SafeReturnPath.of(about.path()).equals(about.path())) {
            request.getSession().setAttribute(NEW_PASSWORD_TARGET, about.path());
        }
    }

    private static void seeOther(HttpServletRequest request, HttpServletResponse response, String path) {
        response.setStatus(HttpServletResponse.SC_SEE_OTHER);
        response.setHeader("Location", request.getContextPath() + path);
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private void endSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        holder.clearContext();
    }

    private static boolean isPrivatePage(HttpServletRequest request) {
        String path = path(request);
        return path.equals("/account") || path.startsWith("/account/") || path.equals("/signup")
                || path.equals("/login");
    }
}
