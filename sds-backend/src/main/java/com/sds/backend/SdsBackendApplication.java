package com.sds.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main Spring Boot application class for the SDS Backend service
 */
@SpringBootApplication
@EnableScheduling
public class SdsBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(SdsBackendApplication.class, args);
    }
}