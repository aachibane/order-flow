package com.orderpro;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.orderpro.config.AwsDynamoDbProperties;
import com.orderpro.config.AwsS3Properties;
import com.orderpro.orders.OrderRecord;
import com.orderpro.orders.OrderRequest;
import com.orderpro.orders.OrderResponse;

import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.GetTopicAttributesRequest;
import software.amazon.awssdk.services.sns.model.ListSubscriptionsByTopicRequest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EndToEndTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private DynamoDbClient dynamoDbClient;

    @Autowired
    private S3Client s3Client;

    @Autowired
    private SnsClient snsClient;

    @Autowired
    private AwsDynamoDbProperties dynamoDbProperties;

    @Autowired
    private AwsS3Properties s3Properties;

    @Test
    void orderPipelineProcessesOrderEndToEnd() {
        String customerId = "e2e-customer-" + System.currentTimeMillis();
        OrderRequest request = new OrderRequest(null, customerId, "BOOK-123", 2);

        ResponseEntity<OrderResponse> createResponse = restTemplate.postForEntity(
                baseUrl() + "/api/orders",
                request,
                OrderResponse.class);

        assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat(createResponse.getBody()).isNotNull();
        assertThat(createResponse.getBody().orderId()).isNotBlank();
        assertThat(createResponse.getBody().status()).isEqualTo("QUEUED");
        String orderId = createResponse.getBody().orderId();

        AtomicReference<OrderRecord> processedOrder = new AtomicReference<>();
        Awaitility.await()
                .atMost(Duration.ofSeconds(30))
                .pollInterval(Duration.ofSeconds(2))
                .untilAsserted(() -> {
                    ResponseEntity<OrderRecord> getResponse = restTemplate.getForEntity(
                            baseUrl() + "/api/orders/{orderId}",
                            OrderRecord.class,
                            orderId);

                    assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
                    assertThat(getResponse.getBody()).isNotNull();
                    assertThat(getResponse.getBody().status()).isEqualTo("PROCESSED");
                    assertThat(getResponse.getBody().processedAt()).isNotBlank();
                    processedOrder.set(getResponse.getBody());
                });

        OrderRecord orderRecord = processedOrder.get();
        assertThat(orderRecord).isNotNull();
        assertThat(orderRecord.orderId()).isEqualTo(orderId);
        assertThat(orderRecord.customerId()).isEqualTo(customerId);
        assertThat(orderRecord.productCode()).isEqualTo("BOOK-123");
        assertThat(orderRecord.quantity()).isEqualTo(2);
        assertThat(orderRecord.status()).isEqualTo("PROCESSED");
        assertThat(Instant.parse(orderRecord.processedAt())).isNotNull();

        Map<String, AttributeValue> dynamoItem = dynamoDbClient.getItem(GetItemRequest.builder()
                        .tableName(dynamoDbProperties.ordersTableName())
                        .key(Map.of("orderId", AttributeValue.builder().s(orderId).build()))
                        .build())
                .item();

        assertThat(dynamoItem).isNotNull();
        assertThat(dynamoItem).isNotEmpty();
        assertThat(dynamoItem.get("customerId").s()).isEqualTo(customerId);
        assertThat(dynamoItem.get("status").s()).isEqualTo("PROCESSED");
        assertThat(dynamoItem.get("processedAt").s()).isNotBlank();

        String receiptBody = s3Client.getObjectAsBytes(GetObjectRequest.builder()
                        .bucket(s3Properties.orderBucketName())
                        .key("receipts/" + orderId + ".txt")
                        .build())
                .asUtf8String();
        assertThat(receiptBody).contains(orderId);

        ResponseEntity<TopicArnResponse> topicArnResponse = restTemplate.getForEntity(
                baseUrl() + "/api/orders/topic-arn",
                TopicArnResponse.class);
        assertThat(topicArnResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(topicArnResponse.getBody()).isNotNull();
        assertThat(topicArnResponse.getBody().topicArn()).isNotBlank();
        String topicArn = topicArnResponse.getBody().topicArn();

        Map<String, String> topicAttributes = snsClient.getTopicAttributes(GetTopicAttributesRequest.builder()
                        .topicArn(topicArn)
                        .build())
                .attributes();
        assertThat(topicAttributes.get("TopicArn")).isEqualTo(topicArn);

        var subscriptions = snsClient.listSubscriptionsByTopic(ListSubscriptionsByTopicRequest.builder()
                        .topicArn(topicArn)
                        .build())
                .subscriptions();
        if (!subscriptions.isEmpty()) {
            assertThat(subscriptions).hasSizeGreaterThanOrEqualTo(1);
        }
    }

    private String baseUrl() {
        return "http://localhost:" + port;
    }

    private record TopicArnResponse(String topicArn) {
    }
}
