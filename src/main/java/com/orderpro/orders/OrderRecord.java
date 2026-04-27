package com.orderpro.orders;

import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonAlias;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

public record OrderRecord(
        String orderId,
        @JsonAlias("customerEmail") String customerId,
        String productCode,
        Integer quantity,
        String status,
        String processedAt
) {
    public Map<String, AttributeValue> toItem() {
        Map<String, AttributeValue> item = new HashMap<>();
        item.put("orderId", AttributeValue.builder().s(orderId).build());
        item.put("customerId", AttributeValue.builder().s(customerId).build());

        if (productCode != null) {
            item.put("productCode", AttributeValue.builder().s(productCode).build());
        }
        if (quantity != null) {
            item.put("quantity", AttributeValue.builder().n(quantity.toString()).build());
        }
        if (status != null) {
            item.put("status", AttributeValue.builder().s(status).build());
        }
        if (processedAt != null) {
            item.put("processedAt", AttributeValue.builder().s(processedAt).build());
        }

        return item;
    }

    public static OrderRecord fromItem(Map<String, AttributeValue> item) {
        return new OrderRecord(
                stringValue(item, "orderId"),
                stringValue(item, "customerId"),
                stringValue(item, "productCode"),
                numberValue(item, "quantity"),
                stringValue(item, "status"),
                stringValue(item, "processedAt"));
    }

    private static String stringValue(Map<String, AttributeValue> item, String key) {
        AttributeValue value = item.get(key);
        return value == null ? null : value.s();
    }

    private static Integer numberValue(Map<String, AttributeValue> item, String key) {
        AttributeValue value = item.get(key);
        return value == null ? null : Integer.valueOf(value.n());
    }
}
