package com.freshbite.config;

import java.net.URI;
import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestHeaderRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.freshbite.admin.StaffActivityFilter;
import com.freshbite.admin.StaffAuthenticationProvider;
import com.freshbite.admin.StaffLoginFailureHandler;

/**
 * Public pages are listed one by one; {@code /admin/**} needs the ADMIN role; everything else is
 * denied (deny by default, F5). CSRF protection stays on for every form (SEC-3); only the signed
 * Stripe webhook is exempt. See specs/003-staff-admin/research.md R2, R3 and
 * contracts/admin-routes.md.
 */
@Configuration
public class SecurityConfig {

    /** Background requests from cart.js, checkout.js and admin.js carry this header. */
    private static final RequestMatcher FETCH = new RequestHeaderRequestMatcher("X-Requested-With", "fetch");
    private static final RequestMatcher STAFF_AREA = PathPatternRequestMatcher.withDefaults().matcher("/admin/**");
    private static final String LOGIN_PAGE = "/admin/login";

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, StaffAuthenticationProvider staffLogin,
            StaffLoginFailureHandler loginFailure, Clock clock) throws Exception {
        // Only staff page requests are remembered for "back to the page you asked for"; a refused
        // background request never is (research.md R3).
        HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
        requestCache.setMatchingRequestParameterName(null);
        requestCache.setRequestMatcher(new AndRequestMatcher(
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/admin/**"),
                new NegatedRequestMatcher(FETCH)));

        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/cart", "/checkout", "/orders/*",
                        "/payment/return", "/payment/cancel", "/payment/simulated/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/cart/add", "/cart/update", "/cart/remove", "/checkout",
                        "/payment/simulated/*/pay", "/payment/simulated/*/cancel", "/payment/webhook").permitAll()
                .requestMatchers("/css/**", "/js/**", "/fonts/**", "/images/**", "/favicon.ico", "/error").permitAll()
                .requestMatchers(HttpMethod.GET, LOGIN_PAGE).permitAll()
                .requestMatchers("/admin", "/admin/**").hasRole("ADMIN")
                .anyRequest().denyAll());

        // The one staff account; no parent manager, so nothing else can log anyone in (research.md R2).
        http.authenticationManager(new ProviderManager(staffLogin));
        http.formLogin(form -> form
                .loginPage(LOGIN_PAGE)
                .loginProcessingUrl(LOGIN_PAGE)
                .usernameParameter("username")
                .passwordParameter("password")
                .successHandler(loginSuccess(requestCache, clock))
                .failureHandler(loginFailure)
                .permitAll());
        http.logout(logout -> logout
                .logoutUrl("/admin/logout")
                .logoutSuccessUrl(LOGIN_PAGE + "?loggedOut")
                .invalidateHttpSession(true)
                .permitAll());
        http.requestCache(cache -> cache.requestCache(requestCache));
        // A new session id at login, so a session id known before login is worthless (session fixation).
        http.sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()));
        http.exceptionHandling(errors -> errors.authenticationEntryPoint(entryPoint()));

        // Stripe cannot send our CSRF token: the webhook is checked by its signature instead (F4).
        // This is the only route without CSRF protection (SEC-3).
        http.csrf(csrf -> csrf.ignoringRequestMatchers(
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/payment/webhook")));
        // A private order link never leaves this site in the Referer header (R-8, research.md R12).
        http.headers(headers -> headers.referrerPolicy(policy -> policy.policy(ReferrerPolicy.SAME_ORIGIN)));
        return http.build();
    }

    /**
     * Not logged in: a background request gets 401 with no body (admin.js stops); a staff page sends
     * the visitor to the staff login; any other closed address keeps the friendly 403 page.
     */
    private static AuthenticationEntryPoint entryPoint() {
        AuthenticationEntryPoint staffLogin = new LoginUrlAuthenticationEntryPoint(LOGIN_PAGE);
        return (request, response, exception) -> {
            if (FETCH.matches(request)) {
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
            } else if (STAFF_AREA.matches(request) || PathPatternRequestMatcher.withDefaults().matcher("/admin")
                    .matches(request)) {
                staffLogin.commence(request, response, exception);
            } else {
                response.sendError(HttpStatus.FORBIDDEN.value());
            }
        };
    }

    /**
     * After a correct login: start the idle clock, then go with 303 to the staff page first asked for
     * (only its path and query, so it can never leave this site) or to the order list.
     */
    private static AuthenticationSuccessHandler loginSuccess(HttpSessionRequestCache requestCache, Clock clock) {
        return (request, response, authentication) -> {
            request.getSession().setAttribute(StaffActivityFilter.LAST_ACTIVE, clock.instant());
            String target = request.getContextPath() + "/admin/orders";
            SavedRequest saved = requestCache.getRequest(request, response);
            if (saved != null) {
                requestCache.removeRequest(request, response);
                URI uri = URI.create(saved.getRedirectUrl());
                target = uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
            }
            response.setStatus(HttpStatus.SEE_OTHER.value());
            response.setHeader("Location", target);
        };
    }
}
