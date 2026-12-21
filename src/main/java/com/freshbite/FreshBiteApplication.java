package com.freshbite;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * Starts the FreshBite ordering website. There are no logins yet, so Spring Boot's generated
 * default user (and its password in the console) is switched off.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class FreshBiteApplication {

    public static void main(String[] args) {
        SpringApplication.run(FreshBiteApplication.class, args);
    }
}
