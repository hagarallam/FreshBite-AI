package com.freshbite.admin;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Ends a staff session after 30 minutes without activity (F5 FR-009, FR-012c; research.md R4).
 * The servlet container counts every request as activity, so the 30-second new-orders check would
 * keep an unattended session open forever. This filter keeps its own time of the last real staff
 * request in the session and leaves {@code GET /admin/orders/check} out of it. It runs after Spring
 * Security (lowest order), on {@code /admin} addresses only.
 */
@Component
public class StaffActivityFilter extends OncePerRequestFilter {

    /** Session attribute: the {@link Instant} of the last real staff request. */
    public static final String LAST_ACTIVE = "staffLastActive";
    static final Duration IDLE_LIMIT = Duration.ofMinutes(30);
    static final String CHECK_PATH = "/admin/orders/check";

    private final Clock clock;

    public StaffActivityFilter(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = path(request);
        return !(path.equals("/admin") || path.startsWith("/admin/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        HttpSession session = request.getSession(false);
        if (session != null && isStaff()) {
            Instant now = clock.instant();
            Instant lastActive = session.getAttribute(LAST_ACTIVE) instanceof Instant instant ? instant : null;
            if (lastActive != null && Duration.between(lastActive, now).compareTo(IDLE_LIMIT) > 0) {
                session.invalidate();
                SecurityContextHolder.clearContext();
                if ("fetch".equals(request.getHeader("X-Requested-With"))) {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                } else {
                    response.sendRedirect(request.getContextPath() + "/admin/login");
                }
                return;
            }
            if (lastActive == null || !isNewOrdersCheck(request)) {
                session.setAttribute(LAST_ACTIVE, now);
            }
        }
        chain.doFilter(request, response);
    }

    private static boolean isStaff() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private static boolean isNewOrdersCheck(HttpServletRequest request) {
        return HttpMethod.GET.matches(request.getMethod()) && CHECK_PATH.equals(path(request));
    }

    private static String path(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }
}
