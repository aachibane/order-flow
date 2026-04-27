package com.orderpro.sns;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.orderpro.config.AwsSnsProperties;

import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sns.model.CreateTopicRequest;

@Component
public class SnsTopicInitializer {

    private static final Logger log = LoggerFactory.getLogger(SnsTopicInitializer.class);
    private static final int MAX_ATTEMPTS = 10;
    private static final long RETRY_DELAY_MS = 2000;

    private final SnsClient snsClient;
    private final AwsSnsProperties snsProperties;
    private String orderTopicArn;

    public SnsTopicInitializer(SnsClient snsClient, AwsSnsProperties snsProperties) {
        this.snsClient = snsClient;
        this.snsProperties = snsProperties;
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
                log.warn("SNS init attempt {}/{} failed: {}. Retrying in {}ms...",
                        attempt, MAX_ATTEMPTS, ex.getMessage(), RETRY_DELAY_MS);
                if (attempt < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Interrupted during SNS initialization", ie);
                    }
                }
            }
        }
        throw new IllegalStateException("SNS initialization failed after " + MAX_ATTEMPTS + " attempts", lastException);
    }

    private void doInitialize() {
        this.orderTopicArn = snsClient.createTopic(CreateTopicRequest.builder()
                        .name(snsProperties.orderTopicName())
                        .build())
                .topicArn();
        log.info("SNS topic '{}' ready. ARN: {}", snsProperties.orderTopicName(), orderTopicArn);
    }

    public String orderTopicArn() {
        return orderTopicArn;
    }
}
