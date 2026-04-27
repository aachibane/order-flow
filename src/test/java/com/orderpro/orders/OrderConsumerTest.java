package com.orderpro.orders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpro.sqs.SqsQueueManager;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageResponse;

@ExtendWith(MockitoExtension.class)
class OrderConsumerTest {

    @Mock
    private SqsClient sqsClient;

    @Mock
    private SqsQueueManager queueManager;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private OrderNotificationService orderNotificationService;

    @Mock
    private OrderReceiptService orderReceiptService;

    private OrderConsumer orderConsumer;

    @BeforeEach
    void setUp() {
        orderConsumer = new OrderConsumer(
                sqsClient,
                queueManager,
                orderRepository,
                orderNotificationService,
                orderReceiptService,
                new ObjectMapper());
    }

    @Test
    void pollOrdersQueueDeletesMessageAfterSuccessfulProcessing() {
        when(queueManager.orderQueueUrl()).thenReturn("http://localhost:4566/000000000000/orders-queue");
        Message message = Message.builder()
                .messageId("msg-1")
                .receiptHandle("rh-1")
                .body("""
                        {"orderId":"order-1","customerId":"cust-1","productCode":"BOOK-123","quantity":1}
                        """)
                .build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of(message)).build());

        orderConsumer.pollOrdersQueue();

        verify(orderRepository).save(any(OrderRecord.class));
        verify(orderNotificationService).notify(any(OrderRecord.class));
        verify(orderReceiptService).upload(any(OrderRecord.class));
        verify(sqsClient).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void pollOrdersQueueKeepsMessageWhenProcessingFails() {
        when(queueManager.orderQueueUrl()).thenReturn("http://localhost:4566/000000000000/orders-queue");
        Message message = Message.builder()
                .messageId("msg-2")
                .receiptHandle("rh-2")
                .body("{ invalid-json")
                .build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of(message)).build());

        orderConsumer.pollOrdersQueue();

        verify(orderRepository, never()).save(any(OrderRecord.class));
        verify(orderNotificationService, never()).notify(any(OrderRecord.class));
        verify(orderReceiptService, never()).upload(any(OrderRecord.class));
        verify(sqsClient, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void pollOrdersQueueKeepsMessageWhenNotificationFails() {
        when(queueManager.orderQueueUrl()).thenReturn("http://localhost:4566/000000000000/orders-queue");
        Message message = Message.builder()
                .messageId("msg-3")
                .receiptHandle("rh-3")
                .body("""
                        {"orderId":"order-3","customerId":"cust-3","productCode":"BOOK-123","quantity":1}
                        """)
                .build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of(message)).build());
        doThrow(new IllegalStateException("SNS publish failed"))
                .when(orderNotificationService).notify(any(OrderRecord.class));

        orderConsumer.pollOrdersQueue();

        verify(orderRepository).save(any(OrderRecord.class));
        verify(orderNotificationService).notify(any(OrderRecord.class));
        verify(orderReceiptService, never()).upload(any(OrderRecord.class));
        verify(sqsClient, never()).deleteMessage(any(DeleteMessageRequest.class));
    }

    @Test
    void pollOrdersQueueKeepsMessageWhenReceiptUploadFails() {
        when(queueManager.orderQueueUrl()).thenReturn("http://localhost:4566/000000000000/orders-queue");
        Message message = Message.builder()
                .messageId("msg-4")
                .receiptHandle("rh-4")
                .body("""
                        {"orderId":"order-4","customerId":"cust-4","productCode":"BOOK-123","quantity":1}
                        """)
                .build();
        when(sqsClient.receiveMessage(any(ReceiveMessageRequest.class)))
                .thenReturn(ReceiveMessageResponse.builder().messages(List.of(message)).build());
        doThrow(new IllegalStateException("S3 upload failed"))
                .when(orderReceiptService).upload(any(OrderRecord.class));

        orderConsumer.pollOrdersQueue();

        verify(orderRepository).save(any(OrderRecord.class));
        verify(orderNotificationService).notify(any(OrderRecord.class));
        verify(orderReceiptService).upload(any(OrderRecord.class));
        verify(sqsClient, never()).deleteMessage(any(DeleteMessageRequest.class));
    }
}
