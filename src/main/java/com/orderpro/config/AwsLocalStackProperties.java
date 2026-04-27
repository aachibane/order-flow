package com.orderpro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aws")
public record AwsLocalStackProperties(
        String endpoint,
        String region,
        Credentials credentials
) {
    public record Credentials(String accessKey, String secretKey) {
    }
}
