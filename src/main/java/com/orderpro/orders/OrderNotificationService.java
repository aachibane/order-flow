package com.orderpro.orders;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpro.sns.SnsTopicInitializer;

import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.PublishRequest;

@Service
public class OrderNotificationService {

    private final SnsClient snsClient;
    private final SnsTopicInitializer topicInitializer;
    private final ObjectMapper objectMapper;

    public OrderNotificationService(
            SnsClient snsClient,
            SnsTopicInitializer topicInitializer,
            ObjectMapper objectMapper
    ) {
        this.snsClient = snsClient;
        this.topicInitializer = topicInitializer;
        this.objectMapper = objectMapper;
    }

    public void notify(OrderRecord orderRecord) {
        String payload = serialize(new NotificationPayload(
                orderRecord.orderId(),
                orderRecord.customerId(),
                orderRecord.status(),
                orderRecord.processedAt()));

        snsClient.publish(PublishRequest.builder()
                .topicArn(topicInitializer.orderTopicArn())
                .message(payload)
                .build());
    }

    private String serialize(NotificationPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize SNS notification payload", ex);
        }
    }

    private record NotificationPayload(
            String orderId,
            String customerId,
            String status,
            String processedAt
    ) {
    }
}
