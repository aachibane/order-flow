package com.orderpro.sqs;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.orderpro.config.AwsSqsProperties;

import software.amazon.awssdk.services.sqs.SqsClient;
import software.amazon.awssdk.services.sqs.model.CreateQueueRequest;
import software.amazon.awssdk.services.sqs.model.GetQueueUrlRequest;

@Component
public class SqsQueueManager {

    private static final Logger log = LoggerFactory.getLogger(SqsQueueManager.class);
    private static final int MAX_ATTEMPTS = 10;
    private static final long RETRY_DELAY_MS = 2000;

    private final SqsClient sqsClient;
    private final AwsSqsProperties sqsProperties;
    private volatile String orderQueueUrl;

    public SqsQueueManager(SqsClient sqsClient, AwsSqsProperties sqsProperties) {
        this.sqsClient = sqsClient;
        this.sqsProperties = sqsProperties;
    }

    @PostConstruct
    public void init() {
        Exception lastException = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                doInitialize();
                return;
            } catch (Exception ex) {
                lastException = ex;
                log.warn("SQS init attempt {}/{} failed: {}. Retrying in {}ms...",
                        attempt, MAX_ATTEMPTS, ex.getMessage(), RETRY_DELAY_MS);
                if (attempt < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Interrupted during SQS initialization", ie);
                    }
                }
            }
        }
        throw new IllegalStateException("SQS initialization failed after " + MAX_ATTEMPTS + " attempts", lastException);
    }

    public String orderQueueUrl() {
        if (orderQueueUrl == null) {
            synchronized (this) {
                if (orderQueueUrl == null) {
                    doInitialize();
                }
            }
        }
        return orderQueueUrl;
    }

    private synchronized void doInitialize() {
        if (orderQueueUrl != null) {
            return;
        }
        String queueName = sqsProperties.orderQueueName();

        sqsClient.createQueue(CreateQueueRequest.builder()
                .queueName(queueName)
                .build());

        this.orderQueueUrl = sqsClient.getQueueUrl(GetQueueUrlRequest.builder()
                        .queueName(queueName)
                        .build())
                .queueUrl();

        log.info("SQS queue '{}' ready. URL: {}", queueName, orderQueueUrl);
    }
}
