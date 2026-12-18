package com.freshbite.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Public pages are listed one by one; everything else is denied (deny by default, F5).
 * CSRF protection stays on for every form (SEC-3). See research.md R9 and contracts/ui-routes.md.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/", "/cart").permitAll()
                .requestMatchers(HttpMethod.POST, "/cart/add", "/cart/update", "/cart/remove").permitAll()
                .requestMatchers("/css/**", "/js/**", "/fonts/**", "/images/**", "/favicon.ico", "/error").permitAll()
                .anyRequest().denyAll());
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
