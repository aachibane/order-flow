package com.orderpro.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpro.sqs.SqsQueueManager;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.SendMessageRequest;
import software.amazon.awssdk.services.sqs.model.SendMessageResponse;

@ExtendWith(MockitoExtension.class)
class OrderCommandServiceTest {

    @Mock
    private SqsClient sqsClient;

    @Mock
    private SqsQueueManager queueManager;

    private OrderCommandService service;

    @BeforeEach
    void setUp() {
        service = new OrderCommandService(sqsClient, queueManager, new ObjectMapper());
    }

    @Test
    void submitOrderSendsMessageToConfiguredQueue() {
        when(queueManager.orderQueueUrl()).thenReturn("http://localhost:4566/000000000000/orders-queue");
        when(sqsClient.sendMessage(any(SendMessageRequest.class))).thenReturn(SendMessageResponse.builder().build());

        OrderRequest request = new OrderRequest(null, "customer-42", "BOOK-123", 2);

        String orderId = service.submitOrder(request);

        assertThat(orderId).isNotBlank();

        ArgumentCaptor<SendMessageRequest> captor = ArgumentCaptor.forClass(SendMessageRequest.class);
        verify(sqsClient).sendMessage(captor.capture());

        SendMessageRequest sentRequest = captor.getValue();
        assertThat(sentRequest.queueUrl()).isEqualTo("http://localhost:4566/000000000000/orders-queue");
        assertThat(sentRequest.messageBody()).contains("\"customerId\":\"customer-42\"");
        assertThat(sentRequest.messageBody()).contains("\"productCode\":\"BOOK-123\"");
        assertThat(sentRequest.messageBody()).contains("\"quantity\":2");
        assertThat(sentRequest.messageBody()).contains("\"orderId\":\"" + orderId + "\"");
    }
}
