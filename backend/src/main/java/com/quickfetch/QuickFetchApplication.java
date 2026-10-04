package com.quickfetch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class QuickFetchApplication {
    public static void main(String[] args) {
        SpringApplication.run(QuickFetchApplication.class, args);
    }
}
