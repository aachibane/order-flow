package com.orderpro.orders;

import java.util.List;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.orderpro.config.AwsDynamoDbProperties;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.CreateTableRequest;
import software.amazon.awssdk.services.dynamodb.model.DescribeTableRequest;
import software.amazon.awssdk.services.dynamodb.model.GlobalSecondaryIndex;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.Projection;
import software.amazon.awssdk.services.dynamodb.model.ProjectionType;
import software.amazon.awssdk.services.dynamodb.model.ResourceNotFoundException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

@Component
public class DynamoDbTableInitializer {

    private static final Logger log = LoggerFactory.getLogger(DynamoDbTableInitializer.class);
    private static final int MAX_ATTEMPTS = 10;
    private static final long RETRY_DELAY_MS = 2000;

    private final DynamoDbClient dynamoDbClient;
    private final AwsDynamoDbProperties dynamoDbProperties;

    public DynamoDbTableInitializer(DynamoDbClient dynamoDbClient, AwsDynamoDbProperties dynamoDbProperties) {
        this.dynamoDbClient = dynamoDbClient;
        this.dynamoDbProperties = dynamoDbProperties;
    }

    @PostConstruct
    public void initialize() {
        Exception lastException = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                doInitialize();
                return;
            } catch (Exception ex) {
                lastException = ex;
                log.warn("DynamoDB init attempt {}/{} failed: {}. Retrying in {}ms...",
                        attempt, MAX_ATTEMPTS, ex.getMessage(), RETRY_DELAY_MS);
                if (attempt < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Interrupted during DynamoDB initialization", ie);
                    }
                }
            }
        }
        throw new IllegalStateException("DynamoDB initialization failed after " + MAX_ATTEMPTS + " attempts", lastException);
    }

    private void doInitialize() {
        String tableName = dynamoDbProperties.ordersTableName();
        if (tableExists(tableName)) {
            log.info("DynamoDB table '{}' already exists.", tableName);
            return;
        }

        dynamoDbClient.createTable(CreateTableRequest.builder()
                .tableName(tableName)
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(
                        AttributeDefinition.builder()
                                .attributeName("orderId")
                                .attributeType(ScalarAttributeType.S)
                                .build(),
                        AttributeDefinition.builder()
                                .attributeName("customerId")
                                .attributeType(ScalarAttributeType.S)
                                .build())
                .keySchema(KeySchemaElement.builder()
                        .attributeName("orderId")
                        .keyType(KeyType.HASH)
                        .build())
                .globalSecondaryIndexes(GlobalSecondaryIndex.builder()
                        .indexName(dynamoDbProperties.customerIdIndexName())
                        .keySchema(List.of(KeySchemaElement.builder()
                                .attributeName("customerId")
                                .keyType(KeyType.HASH)
                                .build()))
                        .projection(Projection.builder()
                                .projectionType(ProjectionType.ALL)
                                .build())
                        .build())
                .build());

        log.info("DynamoDB table '{}' created with GSI '{}'.",
                tableName, dynamoDbProperties.customerIdIndexName());
    }

    private boolean tableExists(String tableName) {
        try {
            dynamoDbClient.describeTable(DescribeTableRequest.builder()
                    .tableName(tableName)
                    .build());
            return true;
        } catch (ResourceNotFoundException ex) {
            return false;
        }
    }
}
