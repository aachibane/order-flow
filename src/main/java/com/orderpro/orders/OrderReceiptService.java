package com.orderpro.orders;

import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Service;

import com.orderpro.config.AwsS3Properties;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Service
public class OrderReceiptService {

    private final S3Client s3Client;
    private final AwsS3Properties s3Properties;

    public OrderReceiptService(S3Client s3Client, AwsS3Properties s3Properties) {
        this.s3Client = s3Client;
        this.s3Properties = s3Properties;
    }

    public String upload(OrderRecord record) {
        String key = receiptKey(record.orderId());
        String body = generateReceipt(record);

        s3Client.putObject(PutObjectRequest.builder()
                        .bucket(s3Properties.orderBucketName())
                        .key(key)
                        .contentType("text/plain")
                        .build(),
                RequestBody.fromString(body, StandardCharsets.UTF_8));

        return key;
    }

    public String read(String orderId) {
        String key = receiptKey(orderId);
        try {
            return s3Client.getObjectAsBytes(GetObjectRequest.builder()
                            .bucket(s3Properties.orderBucketName())
                            .key(key)
                            .build())
                    .asUtf8String();
        } catch (NoSuchKeyException ex) {
            throw new ReceiptNotFoundException(orderId, ex);
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                throw new ReceiptNotFoundException(orderId, ex);
            }
            throw ex;
        }
    }

    private String receiptKey(String orderId) {
        return "receipts/" + orderId + ".txt";
    }

    private String generateReceipt(OrderRecord record) {
        return """
                Order Receipt
                -------------
                orderId: %s
                customerId: %s
                productCode: %s
                quantity: %s
                status: %s
                processedAt: %s
                """.formatted(
                nullSafe(record.orderId()),
                nullSafe(record.customerId()),
                nullSafe(record.productCode()),
                record.quantity() == null ? "" : record.quantity().toString(),
                nullSafe(record.status()),
                nullSafe(record.processedAt()));
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    public static class ReceiptNotFoundException extends RuntimeException {
        public ReceiptNotFoundException(String orderId, Throwable cause) {
            super("Receipt not found for orderId: " + orderId, cause);
        }
    }
}
