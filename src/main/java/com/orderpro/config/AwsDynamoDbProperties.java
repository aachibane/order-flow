package com.orderpro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aws.dynamodb")
public record AwsDynamoDbProperties(
        String ordersTableName,
        String customerIdIndexName
) {
}
