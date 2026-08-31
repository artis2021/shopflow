package com.shopflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * ShopFlow is an e-commerce checkout backend built around two invariants:
 * a product is never oversold and a customer is never double-charged.
 */
@SpringBootApplication
@EnableScheduling
public class ShopFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShopFlowApplication.class, args);
    }
}
