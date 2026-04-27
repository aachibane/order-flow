package com.orderpro.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "aws.apigateway")
public record AwsApiGatewayProperties(
        String apiName,
        String stageName
) {
}
