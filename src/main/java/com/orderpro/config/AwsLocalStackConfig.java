package com.orderpro.config;

import java.net.URI;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.apigateway.ApiGatewayClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsClient;

@Configuration
@EnableConfigurationProperties({
        AwsLocalStackProperties.class,
        AwsSqsProperties.class,
        AwsDynamoDbProperties.class,
        AwsSnsProperties.class,
        AwsS3Properties.class,
        AwsApiGatewayProperties.class
})
public class AwsLocalStackConfig {

    @Bean
    StaticCredentialsProvider awsCredentialsProvider(AwsLocalStackProperties properties) {
        AwsBasicCredentials credentials = AwsBasicCredentials.create(
                properties.credentials().accessKey(),
                properties.credentials().secretKey());
        return StaticCredentialsProvider.create(credentials);
    }

    @Bean
    Region awsRegion(AwsLocalStackProperties properties) {
        return Region.of(properties.region());
    }

    @Bean
    SqsClient sqsClient(
            AwsLocalStackProperties properties,
            StaticCredentialsProvider credentialsProvider,
            Region region
    ) {
        return SqsClient.builder()
                .endpointOverride(URI.create(properties.endpoint()))
                .credentialsProvider(credentialsProvider)
                .region(region)
                .build();
    }

    @Bean
    DynamoDbClient dynamoDbClient(
            AwsLocalStackProperties properties,
            StaticCredentialsProvider credentialsProvider,
            Region region
    ) {
        return DynamoDbClient.builder()
                .endpointOverride(URI.create(properties.endpoint()))
                .credentialsProvider(credentialsProvider)
                .region(region)
                .build();
    }

    @Bean
    SnsClient snsClient(
            AwsLocalStackProperties properties,
            StaticCredentialsProvider credentialsProvider,
            Region region
    ) {
        return SnsClient.builder()
                .endpointOverride(URI.create(properties.endpoint()))
                .credentialsProvider(credentialsProvider)
                .region(region)
                .build();
    }

    @Bean
    S3Client s3Client(
            AwsLocalStackProperties properties,
            StaticCredentialsProvider credentialsProvider,
            Region region
    ) {
        return S3Client.builder()
                .endpointOverride(URI.create(properties.endpoint()))
                .credentialsProvider(credentialsProvider)
                .region(region)
                .forcePathStyle(true)
                .build();
    }

    @Bean
    ApiGatewayClient apiGatewayClient(
            AwsLocalStackProperties properties,
            StaticCredentialsProvider credentialsProvider,
            Region region
    ) {
        return ApiGatewayClient.builder()
                .endpointOverride(URI.create(properties.endpoint()))
                .credentialsProvider(credentialsProvider)
                .region(region)
                .build();
    }
}
