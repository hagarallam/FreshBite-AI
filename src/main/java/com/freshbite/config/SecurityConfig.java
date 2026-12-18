package com.freshbite.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * Public pages are listed one by one; everything else is denied (deny by default, F5).
 * CSRF protection stays on for every form (SEC-3); only the signed Stripe webhook is exempt.
 * See research.md R9 and contracts/ui-routes.md.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/cart", "/checkout", "/orders/*",
                        "/payment/return", "/payment/cancel", "/payment/simulated/*").permitAll()
                .requestMatchers(HttpMethod.POST, "/cart/add", "/cart/update", "/cart/remove", "/checkout",
                        "/payment/simulated/*/pay", "/payment/simulated/*/cancel", "/payment/webhook").permitAll()
                .requestMatchers("/css/**", "/js/**", "/fonts/**", "/images/**", "/favicon.ico", "/error").permitAll()
                .anyRequest().denyAll());
        // Stripe cannot send our CSRF token: the webhook is checked by its signature instead (F4).
        // This is the only route without CSRF protection (SEC-3).
        http.csrf(csrf -> csrf.ignoringRequestMatchers(
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/payment/webhook")));
        // A private order link never leaves this site in the Referer header (R-8, research.md R12).
        http.headers(headers -> headers.referrerPolicy(policy -> policy.policy(ReferrerPolicy.SAME_ORIGIN)));
        return http.build();
    }

    /**
     * No accounts exist yet (staff login comes with F5). An empty user store stops Spring Boot
     * from creating a default user and printing its password in the log (SEC-2).
     */
    @Bean
    UserDetailsService userDetailsService() {
        return new InMemoryUserDetailsManager();
    }
}
