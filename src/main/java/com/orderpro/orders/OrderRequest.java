package com.orderpro.orders;

import com.fasterxml.jackson.annotation.JsonAlias;

public record OrderRequest(
        String orderId,
        @JsonAlias("customerEmail") String customerId,
        String productCode,
        Integer quantity
) {
}
