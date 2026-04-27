package com.orderpro.orders;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.orderpro.apigateway.ApiGatewayInitializer;
import com.orderpro.sns.SnsTopicInitializer;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OrderCommandService orderCommandService;

    @MockBean
    private OrderRepository orderRepository;

    @MockBean
    private SnsTopicInitializer snsTopicInitializer;

    @MockBean
    private OrderReceiptService orderReceiptService;

    @MockBean
    private ApiGatewayInitializer apiGatewayInitializer;

    @Test
    void createOrderReturnsAcceptedAndQueuedStatus() throws Exception {
        when(orderCommandService.submitOrder(new OrderRequest(null, "customer-42", "BOOK-123", 1)))
                .thenReturn("order-123");

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "customerId": "customer-42",
                                  "productCode": "BOOK-123",
                                  "quantity": 1
                                }
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.orderId").value("order-123"))
                .andExpect(jsonPath("$.status").value("QUEUED"));
    }

    @Test
    void getOrderReturnsOrderFromDynamoDb() throws Exception {
        when(orderRepository.findById("order-123"))
                .thenReturn(Optional.of(new OrderRecord(
                        "order-123",
                        "cust-99",
                        "BOOK-123",
                        1,
                        "PROCESSED",
                        "2026-04-26T00:00:00Z")));

        mockMvc.perform(get("/api/orders/order-123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value("order-123"))
                .andExpect(jsonPath("$.customerId").value("cust-99"))
                .andExpect(jsonPath("$.productCode").value("BOOK-123"))
                .andExpect(jsonPath("$.quantity").value(1))
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.processedAt").value("2026-04-26T00:00:00Z"));
    }

    @Test
    void topicArnReturnsCurrentSnsTopicArn() throws Exception {
        when(snsTopicInitializer.orderTopicArn())
                .thenReturn("arn:aws:sns:us-east-1:000000000000:order-notifications");

        mockMvc.perform(get("/api/orders/topic-arn"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topicArn")
                        .value("arn:aws:sns:us-east-1:000000000000:order-notifications"));
    }

    @Test
    void receiptReturnsTextPlainReceipt() throws Exception {
        when(orderReceiptService.read("order-123"))
                .thenReturn("Order Receipt\norderId: order-123\n");

        mockMvc.perform(get("/api/orders/order-123/receipt"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/plain"))
                .andExpect(content().string("Order Receipt\norderId: order-123\n"));
    }

    @Test
    void receiptReturnsNotFoundWhenMissing() throws Exception {
        when(orderReceiptService.read("missing-order"))
                .thenThrow(new OrderReceiptService.ReceiptNotFoundException("missing-order", null));

        mockMvc.perform(get("/api/orders/missing-order/receipt"))
                .andExpect(status().isNotFound());
    }

    @Test
    void gatewayUrlReturnsApiGatewayInvokeUrl() throws Exception {
        when(apiGatewayInitializer.ordersInvokeUrl())
                .thenReturn("http://localhost:4566/restapis/abc123/local/_user_request_/orders");

        mockMvc.perform(get("/api/orders/gateway-url"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gatewayUrl")
                        .value("http://localhost:4566/restapis/abc123/local/_user_request_/orders"));
    }
}
