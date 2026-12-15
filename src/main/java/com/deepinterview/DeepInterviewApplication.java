package com.deepinterview;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class DeepInterviewApplication {

    public static void main(String[] args) {
        SpringApplication.run(DeepInterviewApplication.class, args);
    }
}
