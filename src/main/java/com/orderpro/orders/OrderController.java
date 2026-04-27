package com.orderpro.orders;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.orderpro.apigateway.ApiGatewayInitializer;
import com.orderpro.sns.SnsTopicInitializer;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderCommandService orderCommandService;
    private final OrderRepository orderRepository;
    private final SnsTopicInitializer snsTopicInitializer;
    private final OrderReceiptService orderReceiptService;
    private final ApiGatewayInitializer apiGatewayInitializer;

    public OrderController(
            OrderCommandService orderCommandService,
            OrderRepository orderRepository,
            SnsTopicInitializer snsTopicInitializer,
            OrderReceiptService orderReceiptService,
            ApiGatewayInitializer apiGatewayInitializer
    ) {
        this.orderCommandService = orderCommandService;
        this.orderRepository = orderRepository;
        this.snsTopicInitializer = snsTopicInitializer;
        this.orderReceiptService = orderReceiptService;
        this.apiGatewayInitializer = apiGatewayInitializer;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OrderResponse createOrder(@RequestBody OrderRequest request) {
        String orderId = orderCommandService.submitOrder(request);
        return new OrderResponse(orderId, "QUEUED");
    }

    @GetMapping("/{orderId}")
    public OrderRecord getOrder(@PathVariable String orderId) {
        Optional<OrderRecord> record = orderRepository.findById(orderId);
        return record.orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Order not found: " + orderId));
    }

    @GetMapping("/topic-arn")
    public TopicArnResponse topicArn() {
        return new TopicArnResponse(snsTopicInitializer.orderTopicArn());
    }

    @GetMapping("/gateway-url")
    public GatewayUrlResponse gatewayUrl() {
        return new GatewayUrlResponse(apiGatewayInitializer.ordersInvokeUrl());
    }

    @GetMapping("/{orderId}/receipt")
    public ResponseEntity<String> receipt(@PathVariable String orderId) {
        try {
            String receipt = orderReceiptService.read(orderId);
            return ResponseEntity.ok()
                    .contentType(MediaType.TEXT_PLAIN)
                    .body(receipt);
        } catch (OrderReceiptService.ReceiptNotFoundException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        }
    }

    public record TopicArnResponse(String topicArn) {
    }

    public record GatewayUrlResponse(String gatewayUrl) {
    }
}
