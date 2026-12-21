package com.freshbite.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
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

/**
 * One filter chain for the whole site (specs/004-customer-accounts/research.md R1): the public pages
 * listed one by one, the customer account pages for {@code ROLE_CUSTOMER}, and everything else denied
 * (deny by default). The login is kept in the session. CSRF protection stays on for every form (SEC-3).
 */
@Configuration
public class SecurityConfig {

    /** Background requests from cart.js and account.js carry this header. */
    static final RequestMatcher FETCH = new RequestHeaderRequestMatcher("X-Requested-With", "fetch");
    private static final PathPatternRequestMatcher.Builder PATHS = PathPatternRequestMatcher.withDefaults();
    private static final RequestMatcher ACCOUNT_AREA = new OrRequestMatcher(PATHS.matcher("/account"),
            PATHS.matcher("/account/**"));
    private static final String CUSTOMER_LOGIN_PAGE = "/login";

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
    SecurityFilterChain siteChain(HttpSecurity http, HttpSessionRequestCache customerRequestCache,
            CustomerLoginService customerLogin, CustomerSessionService customerSessions) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/cart").permitAll()
                .requestMatchers(HttpMethod.POST, "/cart/add", "/cart/update", "/cart/remove").permitAll()
                .requestMatchers("/css/**", "/js/**", "/fonts/**", "/images/**", "/favicon.ico", "/error").permitAll()
                .requestMatchers(HttpMethod.GET, "/signup", CUSTOMER_LOGIN_PAGE).permitAll()
                .requestMatchers(HttpMethod.POST, "/signup").permitAll()
                .requestMatchers(HttpMethod.POST, CUSTOMER_LOGIN_PAGE, "/logout").permitAll()
                .requestMatchers("/account", "/account/**").hasRole("CUSTOMER")
                .anyRequest().denyAll());

        // The customer accounts only; no parent manager, so nothing else can log anyone in (R1).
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
        return http.build();
    }

    /**
     * Not logged in on a closed site address: a background request gets 401 with no body; an account
     * page sends the visitor to the customer login; anything else keeps the friendly 403 page.
     */
    private static AuthenticationEntryPoint siteEntryPoint() {
        AuthenticationEntryPoint customerLogin = new LoginUrlAuthenticationEntryPoint(CUSTOMER_LOGIN_PAGE);
        return (request, response, exception) -> {
            if (FETCH.matches(request)) {
                response.setStatus(HttpStatus.UNAUTHORIZED.value());
            } else if (ACCOUNT_AREA.matches(request)) {
                customerLogin.commence(request, response, exception);
            } else {
                response.sendError(HttpStatus.FORBIDDEN.value());
            }
        };
    }
}
