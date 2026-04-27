package com.orderpro;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class OrderProApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderProApplication.class, args);
    }
}
