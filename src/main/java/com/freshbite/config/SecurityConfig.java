package com.freshbite.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.Http403ForbiddenEntryPoint;

/**
 * One filter chain for the whole site. There are no logins yet (customer accounts come with F6),
 * so every page is public: the menu, the cart and the cart forms are listed one by one, and
 * everything else is denied (deny by default, friendly 403 page). CSRF protection stays on for
 * every form (SEC-3): the menu and cart forms carry the token, and static/js/cart.js sends it.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain siteChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/cart").permitAll()
                .requestMatchers(HttpMethod.POST, "/cart/add", "/cart/update", "/cart/remove").permitAll()
                .requestMatchers("/css/**", "/js/**", "/fonts/**", "/images/**", "/favicon.ico", "/error").permitAll()
                .anyRequest().denyAll());
        // Nobody can log in, so a refused address shows the friendly 403 page.
        http.exceptionHandling(errors -> errors.authenticationEntryPoint(new Http403ForbiddenEntryPoint()));
        return http.build();
    }
}
