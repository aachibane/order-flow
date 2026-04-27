package com.orderpro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aws.sqs")
public record AwsSqsProperties(String orderQueueName) {
}
