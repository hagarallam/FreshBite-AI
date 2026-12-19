package com.freshbite.account;

import java.io.IOException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.util.matcher.RequestHeaderRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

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
            CustomerSessionService.RequestKind kind = FETCH.matches(request)
                    ? CustomerSessionService.RequestKind.FETCH
                    : CustomerSessionService.RequestKind.PAGE;
            switch (sessions.decide(principal, kind)) {
                case END_AS_VISITOR -> endSession(request);
                default -> {
                    // CONTINUE; the new-password decisions are handled from US7 on.
                }
            }
        }
        chain.doFilter(request, response);
    }

    private void endSession(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        holder.clearContext();
    }

    private static boolean isPrivatePage(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals("/account") || path.startsWith("/account/") || path.equals("/signup")
                || path.equals("/login");
    }
}
