package com.orderpro.orders;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.orderpro.config.AwsDynamoDbProperties;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

@Repository
public class OrderRepository {

    private final DynamoDbClient dynamoDbClient;
    private final AwsDynamoDbProperties dynamoDbProperties;

    public OrderRepository(DynamoDbClient dynamoDbClient, AwsDynamoDbProperties dynamoDbProperties) {
        this.dynamoDbClient = dynamoDbClient;
        this.dynamoDbProperties = dynamoDbProperties;
    }

    public void save(OrderRecord record) {
        dynamoDbClient.putItem(PutItemRequest.builder()
                .tableName(dynamoDbProperties.ordersTableName())
                .item(record.toItem())
                .build());
    }

    public Optional<OrderRecord> findById(String orderId) {
        Map<String, AttributeValue> key = Map.of(
                "orderId", AttributeValue.builder().s(orderId).build());

        Map<String, AttributeValue> item = dynamoDbClient.getItem(GetItemRequest.builder()
                        .tableName(dynamoDbProperties.ordersTableName())
                        .key(key)
                        .build())
                .item();

        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(OrderRecord.fromItem(item));
    }

    public List<OrderRecord> findByCustomerId(String customerId) {
        Map<String, AttributeValue> values = Map.of(
                ":customerId", AttributeValue.builder().s(customerId).build());

        return dynamoDbClient.query(QueryRequest.builder()
                        .tableName(dynamoDbProperties.ordersTableName())
                        .indexName(dynamoDbProperties.customerIdIndexName())
                        .keyConditionExpression("customerId = :customerId")
                        .expressionAttributeValues(values)
                        .build())
                .items()
                .stream()
                .map(OrderRecord::fromItem)
                .toList();
    }
}
