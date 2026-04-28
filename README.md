# order-flow

Async order processing built with **Spring Boot 3** and **AWS SDK v2**, running entirely on **LocalStack** — no real AWS account needed.

An order submitted via REST is queued in SQS, picked up by a background consumer, persisted to DynamoDB, broadcast over SNS, and stored as a receipt in S3. The full pipeline is also fronted by a LocalStack API Gateway with HTTP proxy integration.

---

## Architecture

```
Client
  │
  ▼
LocalStack API Gateway          ← HTTP_PROXY to Spring Boot
  │  POST /orders
  │  GET  /orders/{orderId}
  ▼
Spring Boot (port 8080)
  │  OrderController
  │  OrderCommandService
  ▼
SQS  orders-queue               ← order enqueued with QUEUED status
  │
  ▼
OrderConsumer  (@Scheduled, every 5 s, long-poll)
  ├──▶ DynamoDB  orders          ← status updated to PROCESSED
  ├──▶ SNS       order-notifications  ← event published
  └──▶ S3        order-receipts/receipts/{orderId}.txt
         │
         ▼
  SQS message deleted           ← only after all steps succeed
```

### AWS resources created at startup

| Service     | Resource                  | Config key                          |
|-------------|---------------------------|-------------------------------------|
| SQS         | `orders-queue`            | `aws.sqs.order-queue-name`          |
| DynamoDB    | `orders` table + GSI      | `aws.dynamodb.orders-table-name`    |
| DynamoDB    | GSI on `customerId`       | `aws.dynamodb.customer-id-index-name` |
| SNS         | `order-notifications`     | `aws.sns.order-topic-name`          |
| S3          | `order-receipts`          | `aws.s3.order-bucket-name`          |
| API Gateway | `order-api` → `local` stage | `aws.apigateway.api-name` / `stage-name` |

All initializers retry up to **10 times with a 2 s delay** to tolerate slow LocalStack startup.

---

## Tech stack

| Layer | Technology |
|-------|-----------|
| Framework | Spring Boot 3.3.5 |
| Language | Java 17 (source), runs on Java 17+ |
| AWS SDK | AWS SDK for Java v2 (2.30.30) |
| Local AWS | LocalStack (Pro) |
| Build | Maven |
| Testing | JUnit 5, Mockito, Awaitility |

---

## Prerequisites

- **Java 17+** (tested on Eclipse Adoptium JDK 17 and 25)
- **Docker Desktop** (running)
- **LocalStack Pro auth token** — free trial at [app.localstack.cloud](https://app.localstack.cloud)

---

## Running locally

### 1. Start LocalStack

```bash
# Windows PowerShell / CMD
set LOCALSTACK_AUTH_TOKEN=<your-token>
docker-compose up -d

# Git Bash / macOS / Linux
export LOCALSTACK_AUTH_TOKEN=<your-token>
docker-compose up -d
```

Wait until healthy:

```bash
curl http://localhost:4566/_localstack/health
# "sqs": "available", "dynamodb": "available", "s3": "available", "sns": "available", "apigateway": "available"
```

### 2. Start the application

From IntelliJ: run `OrderProApplication`.

From the terminal (requires `mvn` on PATH):

```bash
mvn spring-boot:run
```

On first startup the app creates all AWS resources automatically and logs:

```
SQS queue 'orders-queue' ready.
DynamoDB table 'orders' created with GSI 'customerId-index'.
S3 bucket 'order-receipts' created.
SNS topic 'order-notifications' ready. ARN: arn:aws:sns:us-east-1:...
API Gateway invoke URL: http://localhost:4566/restapis/.../local/_user_request_/orders
```

---

## API reference

### Submit an order

```bash
curl -s -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"customerId":"cust-1","productCode":"BOOK-42","quantity":3}'
```

```json
{"orderId":"f3f54492-...","status":"QUEUED"}
```

### Poll order status

```bash
curl -s http://localhost:8080/api/orders/{orderId}
```

```json
{
  "orderId": "f3f54492-...",
  "customerId": "cust-1",
  "productCode": "BOOK-42",
  "quantity": 3,
  "status": "PROCESSED",
  "processedAt": "2026-04-26T02:37:29.746997600Z"
}
```

### Fetch S3 receipt

```bash
curl -s http://localhost:8080/api/orders/{orderId}/receipt
```

```
Order Receipt
-------------
orderId: f3f54492-...
customerId: cust-1
productCode: BOOK-42
quantity: 3
status: PROCESSED
processedAt: 2026-04-26T02:37:29.746997600Z
```

### Inspect infrastructure endpoints

```bash
# API Gateway invoke URL
curl -s http://localhost:8080/api/orders/gateway-url

# SNS topic ARN
curl -s http://localhost:8080/api/orders/topic-arn
```

### Submit via API Gateway (bypasses Spring Boot directly)

```bash
# Get the gateway URL first
GATEWAY_URL=$(curl -s http://localhost:8080/api/orders/gateway-url | grep -o '"gatewayUrl":"[^"]*"' | cut -d'"' -f4)

curl -s -X POST "$GATEWAY_URL" \
  -H "Content-Type: application/json" \
  -d '{"customerId":"cust-2","productCode":"PEN-10","quantity":1}'
```

---

## Running tests

### Unit tests only (no LocalStack needed)

```bash
mvn test -Dtest="OrderControllerTest,OrderCommandServiceTest,OrderConsumerTest"
```

### End-to-end test (requires LocalStack running)

```bash
mvn test -Dtest=EndToEndTest
```

The E2E test:
1. POSTs an order and asserts `QUEUED` response
2. Polls until status is `PROCESSED` (up to 30 s via Awaitility)
3. Verifies the DynamoDB item directly
4. Verifies the S3 receipt is readable
5. Verifies the SNS topic exists and has the correct ARN

### Full suite

```bash
mvn test
# Tests run: 13, Failures: 0, Errors: 0, Skipped: 1
```

> `OrderProApplicationTests` is `@Disabled` — it requires a live LocalStack context that `EndToEndTest` already covers.

---

## Configuration

All settings live in `src/main/resources/application.properties`:

```properties
aws.endpoint=http://localhost:4566
aws.region=us-east-1
aws.credentials.access-key=test
aws.credentials.secret-key=test

aws.sqs.order-queue-name=orders-queue
aws.dynamodb.orders-table-name=orders
aws.dynamodb.customer-id-index-name=customerId-index
aws.sns.order-topic-name=order-notifications
aws.s3.order-bucket-name=order-receipts
aws.apigateway.api-name=order-api
aws.apigateway.stage-name=local
```

---

## Project structure

```
src/main/java/com/orderpro/
├── OrderProApplication.java
├── apigateway/
│   └── ApiGatewayInitializer.java     # Creates REST API + HTTP_PROXY methods on startup
├── config/
│   ├── AwsLocalStackConfig.java       # Builds all AWS SDK clients
│   └── Aws*Properties.java            # @ConfigurationProperties records per service
├── orders/
│   ├── OrderController.java           # REST endpoints
│   ├── OrderCommandService.java       # Validates + enqueues to SQS
│   ├── OrderConsumer.java             # @Scheduled SQS poll + full pipeline
│   ├── OrderRepository.java           # DynamoDB read/write
│   ├── OrderNotificationService.java  # SNS publish
│   ├── OrderReceiptService.java       # S3 upload + read
│   ├── DynamoDbTableInitializer.java  # Creates table + GSI on startup
│   └── OrderRecord / OrderRequest / OrderResponse
├── s3/
│   └── S3BucketInitializer.java
├── sns/
│   └── SnsTopicInitializer.java
└── sqs/
    └── SqsQueueManager.java           # Creates queue on startup, exposes URL

src/test/java/com/orderpro/
├── EndToEndTest.java                  # Full pipeline test against LocalStack
└── orders/
    ├── OrderControllerTest.java       # MockMvc slice tests
    ├── OrderCommandServiceTest.java   # Unit test
    └── OrderConsumerTest.java         # Unit test
```

---

## Notes

- **Java 25 compatibility** — Spring Boot 3.3.5 ships Byte Buddy 1.14.19 which tops out at Java 23. This project overrides to `1.15.11` and passes `-Dnet.bytebuddy.experimental=true` via Surefire so Mockito-based tests work on Java 25+.
- **S3 path-style access** — `S3Client` is built with `forcePathStyle(true)`, required for LocalStack.
- **API Gateway → Spring Boot networking** — The HTTP_PROXY integration uses `http://host.docker.internal:8080` so the LocalStack container can reach the Spring Boot process running on the host (Windows/Mac Docker).
- **At-least-once delivery** — The SQS message is only deleted after DynamoDB, SNS, and S3 steps all succeed. A failure leaves the message in the queue for retry on the next poll cycle.
