package com.orderpro.s3;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.orderpro.config.AwsS3Properties;

import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.HeadBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Component
public class S3BucketInitializer {

    private static final Logger log = LoggerFactory.getLogger(S3BucketInitializer.class);
    private static final int MAX_ATTEMPTS = 10;
    private static final long RETRY_DELAY_MS = 2000;

    private final S3Client s3Client;
    private final AwsS3Properties s3Properties;

    public S3BucketInitializer(S3Client s3Client, AwsS3Properties s3Properties) {
        this.s3Client = s3Client;
        this.s3Properties = s3Properties;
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
                log.warn("S3 init attempt {}/{} failed: {}. Retrying in {}ms...",
                        attempt, MAX_ATTEMPTS, ex.getMessage(), RETRY_DELAY_MS);
                if (attempt < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Interrupted during S3 initialization", ie);
                    }
                }
            }
        }
        throw new IllegalStateException("S3 initialization failed after " + MAX_ATTEMPTS + " attempts", lastException);
    }

    private void doInitialize() {
        String bucketName = s3Properties.orderBucketName();
        if (bucketExists(bucketName)) {
            log.info("S3 bucket '{}' already exists.", bucketName);
            return;
        }

        s3Client.createBucket(CreateBucketRequest.builder()
                .bucket(bucketName)
                .build());
        log.info("S3 bucket '{}' created.", bucketName);
    }

    private boolean bucketExists(String bucketName) {
        try {
            s3Client.headBucket(HeadBucketRequest.builder()
                    .bucket(bucketName)
                    .build());
            return true;
        } catch (NoSuchBucketException ex) {
            return false;
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return false;
            }
            throw ex;
        }
    }
}
