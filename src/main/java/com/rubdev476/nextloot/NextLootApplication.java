package com.rubdev476.nextloot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main entry point for the NextLoot API Spring Boot application.
 * Bootstraps the modular hexagonal monolith for the Next Loot Hardware &amp; Gaming marketplace.
 */
@SpringBootApplication
public class NextLootApplication {

    /**
     * Starts the embedded Spring Boot application context.
     *
     * @param args command-line arguments passed at startup.
     */
    public static void main(String[] args) {
        SpringApplication.run(NextLootApplication.class, args);
    }
}
