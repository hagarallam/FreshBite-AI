package com.freshbite.config;

import java.net.URI;
import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authorization.AuthorityAuthorizationManager;
import org.springframework.security.authorization.AuthorizationManagers;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestHeaderRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import com.freshbite.account.CustomerAuthenticationProvider;
import com.freshbite.account.CustomerLoginFailureHandler;
import com.freshbite.account.CustomerLoginService;
import com.freshbite.account.CustomerLoginSuccessHandler;
import com.freshbite.account.CustomerSessionFilter;
import com.freshbite.account.CustomerSessionService;
import com.freshbite.admin.StaffActivityFilter;
import com.freshbite.admin.StaffAuthenticationProvider;
import com.freshbite.admin.StaffLoginFailureHandler;

/**
 * Two filter chains on one site (specs/004-customer-accounts/research.md R1):
 * <ol>
 * <li>{@code staffChain} for {@code /admin} and {@code /admin/**}: the F5 staff rules, unchanged
 * (specs/003-staff-admin/research.md R2, R3).</li>
 * <li>{@code siteChain} for every other address: the public pages listed one by one, the customer
 * account pages and checkout for {@code ROLE_CUSTOMER}, and everything else denied (deny by
 * default). Since C-4 (specs/006-menu-search-and-login-checkout/research.md R3) a visitor who opens
 * or sends checkout goes to the login page, which comes back to checkout; staff get 403.</li>
 * </ol>
 * Both keep the login in the session, so one browser session holds one login: a customer is refused
 * on staff pages and staff are refused on customer pages. CSRF protection stays on for every form
 * (SEC-3); only the signed Stripe webhook is exempt.
 */
@Configuration
public class SecurityConfig {

    /** Background requests from cart.js, checkout.js, account.js and admin.js carry this header. */
    static final RequestMatcher FETCH = new RequestHeaderRequestMatcher("X-Requested-With", "fetch");
    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();
    private static final RequestMatcher STAFF_AREA = new OrRequestMatcher(PATHS.matcher("/admin"),
            PATHS.matcher("/admin/**"));
    private static final RequestMatcher ACCOUNT_AREA = new OrRequestMatcher(PATHS.matcher("/account"),
            PATHS.matcher("/account/**"));
    private static final RequestMatcher CHECKOUT = PATHS.matcher("/checkout");
    /** The login page that comes back to checkout afterwards (US4). */
    private static final String CUSTOMER_LOGIN_FOR_CHECKOUT = "/login?from=/checkout";
    private static final String STAFF_LOGIN_PAGE = "/admin/login";
    private static final String CUSTOMER_LOGIN_PAGE = "/login";

    // ---------------------------------------------------------------- staff (F5)

    @Bean
    @Order(1)
    SecurityFilterChain staffChain(HttpSecurity http, StaffAuthenticationProvider staffLogin,
            StaffLoginFailureHandler loginFailure, Clock clock) throws Exception {
        // Only staff page requests are remembered for "back to the page you asked for"; a refused
        // background request never is (specs/003-staff-admin/research.md R3).
        HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
        requestCache.setMatchingRequestParameterName(null);
        requestCache.setRequestMatcher(new AndRequestMatcher(
                PATHS.matcher(HttpMethod.GET, "/admin/**"),
                new NegatedRequestMatcher(FETCH)));

        http.securityMatcher(STAFF_AREA);
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, STAFF_LOGIN_PAGE).permitAll()
                .anyRequest().hasRole("ADMIN"));

        // The one staff account; no parent manager, so nothing else can log anyone in here.
        http.authenticationManager(new ProviderManager(staffLogin));
        http.formLogin(form -> form
                .loginPage(STAFF_LOGIN_PAGE)
                .loginProcessingUrl(STAFF_LOGIN_PAGE)
                .usernameParameter("username")
                .passwordParameter("password")
                .successHandler(staffLoginSuccess(requestCache, clock))
                .failureHandler(loginFailure)
                .permitAll());
        http.logout(logout -> logout
                .logoutUrl("/admin/logout")
                .logoutSuccessUrl(STAFF_LOGIN_PAGE + "?loggedOut")
                .invalidateHttpSession(true)
                .permitAll());
        http.requestCache(cache -> cache.requestCache(requestCache));
        // A new session id at login, so a session id known before login is worthless (session fixation).
        http.sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()));
        http.exceptionHandling(errors -> errors.authenticationEntryPoint(staffEntryPoint())
                .accessDeniedHandler(staffAccessDenied()));
        // A private order link never leaves this site in the Referer header (R-8).
        http.headers(headers -> headers.referrerPolicy(policy -> policy.policy(ReferrerPolicy.SAME_ORIGIN)));
        return http.build();
    }

    /**
     * Not logged in on a staff address: a background request gets 401 with no body (admin.js stops);
     * a staff page sends the visitor to the staff login.
     */
    private static AuthenticationEntryPoint staffEntryPoint() {
        AuthenticationEntryPoint staffLogin = new LoginUrlAuthenticationEntryPoint(STAFF_LOGIN_PAGE);
        return (request, response, exception) -> {
            if (FETCH.matches(request)) {
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
            } else {
                staffLogin.commence(request, response, exception);
            }
        };
    }

    /**
     * A staff form sent after the session ended (specs/008 spec.md Edge Cases): its CSRF token ended
     * with the session, so the form is refused before the login rule runs. When the browser still
     * sends the id of a session the server no longer has, staff go to the staff login (a background
     * request gets 401, and admin.js reloads to the login). Nothing is saved. Every other refusal,
     * including a form without its token in a live session or with no session at all, keeps the
     * friendly 403 page (SEC-3).
     */
    private static AccessDeniedHandler staffAccessDenied() {
        AccessDeniedHandler forbidden = new AccessDeniedHandlerImpl();
        return (request, response, denied) -> {
            boolean sessionEnded = request.getRequestedSessionId() != null && !request.isRequestedSessionIdValid();
            if (denied instanceof CsrfException && sessionEnded) {
                if (FETCH.matches(request)) {
                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                } else {
                    response.sendRedirect(request.getContextPath() + STAFF_LOGIN_PAGE);
                }
                return;
            }
            forbidden.handle(request, response, denied);
        };
    }

    /**
     * After a correct staff login: start the idle clock, then go with 303 to the staff page first
     * asked for (only its path and query, so it can never leave this site) or to the order list.
     */
    private static AuthenticationSuccessHandler staffLoginSuccess(HttpSessionRequestCache requestCache, Clock clock) {
        return (request, response, authentication) -> {
            request.getSession().setAttribute(StaffActivityFilter.LAST_ACTIVE, clock.instant());
            String target = request.getContextPath() + "/admin/orders";
            SavedRequest saved = requestCache.getRequest(request, response);
            if (saved != null) {
                requestCache.removeRequest(request, response);
                target = pathAndQuery(saved);
            }
            response.setStatus(HttpStatus.SEE_OTHER.value());
            response.setHeader("Location", target);
        };
    }

    // ---------------------------------------------------------------- the rest of the site (F1-F4, F6, F7)

    /**
     * The customer request cache: only a refused, non-background {@code GET /account/**} is remembered,
     * so after login the customer goes back to that account page (research.md R7).
     */
    @Bean
    HttpSessionRequestCache customerRequestCache() {
        HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
        requestCache.setMatchingRequestParameterName(null);
        requestCache.setRequestMatcher(new AndRequestMatcher(
                new OrRequestMatcher(PATHS.matcher(HttpMethod.GET, "/account"),
                        PATHS.matcher(HttpMethod.GET, "/account/**")),
                new NegatedRequestMatcher(FETCH)));
        return requestCache;
    }

    @Bean
    @Order(2)
    SecurityFilterChain siteChain(HttpSecurity http, HttpSessionRequestCache customerRequestCache,
            CustomerLoginService customerLogin, CustomerSessionService customerSessions) throws Exception {
        // Sign-up and the login page are for visitors and customers, never for staff (403).
        var notStaff = AuthorizationManagers.<RequestAuthorizationContext>not(
                AuthorityAuthorizationManager.hasRole("ADMIN"));

        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/cart", "/orders/*",
                        "/payment/return", "/payment/cancel", "/payment/simulated/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/cart/add", "/cart/update", "/cart/remove",
                        "/payment/simulated/*/pay", "/payment/simulated/*/cancel", "/payment/webhook").permitAll()
                // Only a customer orders (US4, C-4): GET and POST /checkout. Staff fall to the 403 page.
                .requestMatchers(HttpMethod.GET, "/checkout").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.POST, "/checkout").hasRole("CUSTOMER")
                .requestMatchers("/css/**", "/js/**", "/fonts/**", "/images/**", "/favicon.ico", "/error").permitAll()
                // The host's health check (docs/DEPLOY-RAILWAY.md). Other /actuator paths fall to denyAll.
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                // Uploaded dish photos are public, like the menu (feature 008); only reading them.
                .requestMatchers(HttpMethod.GET, "/dish-photos/*").permitAll()
                .requestMatchers(HttpMethod.HEAD, "/dish-photos/*").permitAll()
                .requestMatchers(HttpMethod.GET, "/signup", CUSTOMER_LOGIN_PAGE).access(notStaff)
                .requestMatchers(HttpMethod.POST, "/signup").access(notStaff)
                .requestMatchers(HttpMethod.POST, CUSTOMER_LOGIN_PAGE, "/logout").permitAll()
                .requestMatchers("/account", "/account/**").hasRole("CUSTOMER")
                .anyRequest().denyAll());

        // The customer accounts only; no parent manager, so staff credentials never work here (R1).
        http.authenticationManager(new ProviderManager(new CustomerAuthenticationProvider(customerLogin)));
        http.formLogin(form -> form
                .loginPage(CUSTOMER_LOGIN_PAGE)
                .loginProcessingUrl(CUSTOMER_LOGIN_PAGE)
                .usernameParameter("email")
                .passwordParameter("password")
                .successHandler(new CustomerLoginSuccessHandler(customerRequestCache))
                .failureHandler(new CustomerLoginFailureHandler()));
        // Log out ends the whole session (the cart too) and goes to the menu with 303.
        http.logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessHandler((request, response, authentication) -> {
                    response.setStatus(HttpStatus.SEE_OTHER.value());
                    response.setHeader("Location", request.getContextPath() + "/");
                })
                .invalidateHttpSession(true)
                .clearAuthentication(true));
        // Every request of a logged-in customer is checked against the account (research.md R4, R5).
        http.addFilterBefore(new CustomerSessionFilter(customerSessions), AnonymousAuthenticationFilter.class);
        http.requestCache(cache -> cache.requestCache(customerRequestCache));
        // A new session id at login, so a session id known before login is worthless (session fixation).
        http.sessionManagement(session -> session.sessionFixation(fixation -> fixation.changeSessionId()));
        http.exceptionHandling(errors -> errors.authenticationEntryPoint(siteEntryPoint()));

        // Stripe cannot send our CSRF token: the webhook is checked by its signature instead (F4).
        // This is the only route without CSRF protection (SEC-3).
        http.csrf(csrf -> csrf.ignoringRequestMatchers(PATHS.matcher(HttpMethod.POST, "/payment/webhook")));
        // A private order link never leaves this site in the Referer header (R-8).
        http.headers(headers -> headers.referrerPolicy(policy -> policy.policy(ReferrerPolicy.SAME_ORIGIN)));
        return http.build();
    }

    /**
     * Not logged in on a closed site address: a background request gets 401 with no body (checkout.js
     * then opens the login page); checkout, opened or sent as a plain form, goes with 303 to the login
     * page that comes back to checkout (US4); an account page sends the visitor to the customer login;
     * anything else keeps the friendly 403 page.
     */
    private static AuthenticationEntryPoint siteEntryPoint() {
        AuthenticationEntryPoint customerLogin = new LoginUrlAuthenticationEntryPoint(CUSTOMER_LOGIN_PAGE);
        return (request, response, exception) -> {
            if (FETCH.matches(request)) {
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
            } else if (CHECKOUT.matches(request)) {
                response.setStatus(HttpStatus.SEE_OTHER.value());
                response.setHeader("Location", request.getContextPath() + CUSTOMER_LOGIN_FOR_CHECKOUT);
            } else if (ACCOUNT_AREA.matches(request)) {
                customerLogin.commence(request, response, exception);
            } else {
                response.sendError(HttpStatus.FORBIDDEN.value());
            }
        };
    }

    /** Only the path and query of a remembered request, so the redirect can never leave this site. */
    static String pathAndQuery(SavedRequest saved) {
        URI uri = URI.create(saved.getRedirectUrl());
        return uri.getRawPath() + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
    }
}
