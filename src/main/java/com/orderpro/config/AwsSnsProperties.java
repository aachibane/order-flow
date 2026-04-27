package com.orderpro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aws.sns")
public record AwsSnsProperties(String orderTopicName) {
}
