package com.freshbite;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Starts the FreshBite ordering website. Scheduling runs the 30-minute unpaid-order job (F4, FR-040). */
@SpringBootApplication
@EnableScheduling
public class FreshBiteApplication {

    public static void main(String[] args) {
        SpringApplication.run(FreshBiteApplication.class, args);
    }
}
