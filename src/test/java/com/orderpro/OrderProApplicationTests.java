package com.orderpro;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Full context load requires LocalStack at localhost:4566.
// End-to-end coverage is already provided by EndToEndTest.
@Disabled("Requires LocalStack running at localhost:4566 — use EndToEndTest instead")
@SpringBootTest
class OrderProApplicationTests {

    @Test
    void contextLoads() {
    }
}
