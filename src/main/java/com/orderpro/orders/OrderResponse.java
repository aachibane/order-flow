package com.orderpro.orders;

public record OrderResponse(
        String orderId,
        String status
) {
}
