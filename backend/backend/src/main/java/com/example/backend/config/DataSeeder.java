package com.example.backend.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DataSeeder implements CommandLineRunner {

    @Override
    public void run(String... args) {
        // Datasets are now user-scoped; each account creates and imports its own datasets.
    }
}
