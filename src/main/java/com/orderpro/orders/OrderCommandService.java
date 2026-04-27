package com.orderpro.orders;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpro.sqs.SqsQueueManager;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;

@Service
public class OrderCommandService {

    private final SqsClient sqsClient;
    private final SqsQueueManager queueManager;
    private final ObjectMapper objectMapper;

    public OrderCommandService(
            SqsClient sqsClient,
            SqsQueueManager queueManager,
            ObjectMapper objectMapper
    ) {
        this.sqsClient = sqsClient;
        this.queueManager = queueManager;
        this.objectMapper = objectMapper;
    }

    public String submitOrder(OrderRequest request) {
        String orderId = request.orderId() == null || request.orderId().isBlank()
                ? UUID.randomUUID().toString()
                : request.orderId();

        OrderRequest messagePayload = new OrderRequest(
                orderId,
                request.customerId(),
                request.productCode(),
                request.quantity());

        String body = serialize(messagePayload);

        sqsClient.sendMessage(SendMessageRequest.builder()
                .queueUrl(queueManager.orderQueueUrl())
                .messageBody(body)
                .build());

        return orderId;
    }

    private String serialize(OrderRequest request) {
        try {
            return objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize order request", ex);
        }
    }
}
