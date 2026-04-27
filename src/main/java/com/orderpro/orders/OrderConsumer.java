package com.orderpro.orders;

import java.time.Instant;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orderpro.sqs.SqsQueueManager;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.DeleteMessageRequest;
import software.amazon.awssdk.services.sqs.model.Message;
import software.amazon.awssdk.services.sqs.model.ReceiveMessageRequest;

@Component
public class OrderConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderConsumer.class);

    private final SqsClient sqsClient;
    private final SqsQueueManager queueManager;
    private final OrderRepository orderRepository;
    private final OrderNotificationService orderNotificationService;
    private final OrderReceiptService orderReceiptService;
    private final ObjectMapper objectMapper;

    public OrderConsumer(
            SqsClient sqsClient,
            SqsQueueManager queueManager,
            OrderRepository orderRepository,
            OrderNotificationService orderNotificationService,
            OrderReceiptService orderReceiptService,
            ObjectMapper objectMapper
    ) {
        this.sqsClient = sqsClient;
        this.queueManager = queueManager;
        this.orderRepository = orderRepository;
        this.orderNotificationService = orderNotificationService;
        this.orderReceiptService = orderReceiptService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelay = 5000)
    public void pollOrdersQueue() {
        String queueUrl = queueManager.orderQueueUrl();
        log.info("Polling SQS queue for orders: {}", queueUrl);

        List<Message> messages = sqsClient.receiveMessage(ReceiveMessageRequest.builder()
                        .queueUrl(queueUrl)
                        .waitTimeSeconds(5)
                        .maxNumberOfMessages(10)
                        .build())
                .messages();

        if (messages.isEmpty()) {
            log.debug("No order messages received in this polling cycle.");
            return;
        }

        log.info("Received {} order message(s) from SQS.", messages.size());
        for (Message message : messages) {
            processMessage(queueUrl, message);
        }
    }

    private void processMessage(String queueUrl, Message message) {
        log.info("Processing messageId={}...", message.messageId());
        try {
            OrderRecord incoming = deserialize(message.body());
            OrderRecord processed = new OrderRecord(
                    incoming.orderId(),
                    incoming.customerId(),
                    incoming.productCode(),
                    incoming.quantity(),
                    "PROCESSED",
                    Instant.now().toString());

            orderRepository.save(processed);
            log.info("Saved orderId={} to DynamoDB with status=PROCESSED.", processed.orderId());

            orderNotificationService.notify(processed);
            log.info("Published SNS notification for orderId={}.", processed.orderId());

            String receiptKey = orderReceiptService.upload(processed);
            log.info("Uploaded receipt to S3 for orderId={} at key={}.", processed.orderId(), receiptKey);

            sqsClient.deleteMessage(DeleteMessageRequest.builder()
                    .queueUrl(queueUrl)
                    .receiptHandle(message.receiptHandle())
                    .build());
            log.info("Deleted messageId={} from SQS after successful processing.", message.messageId());
        } catch (Exception ex) {
            log.error("Failed to process messageId={}. Message will remain in queue for retry.",
                    message.messageId(), ex);
        }
    }

    private OrderRecord deserialize(String body) {
        try {
            return objectMapper.readValue(body, OrderRecord.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to deserialize order message body", ex);
        }
    }
}
