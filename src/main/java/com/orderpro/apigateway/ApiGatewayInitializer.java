package com.orderpro.apigateway;

import java.util.Map;
import java.util.Optional;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.orderpro.config.AwsApiGatewayProperties;
import com.orderpro.config.AwsLocalStackProperties;

import software.amazon.awssdk.services.apigateway.ApiGatewayClient;
import software.amazon.awssdk.services.apigateway.model.CreateDeploymentRequest;
import software.amazon.awssdk.services.apigateway.model.CreateResourceRequest;
import software.amazon.awssdk.services.apigateway.model.CreateRestApiRequest;
import software.amazon.awssdk.services.apigateway.model.GetResourcesRequest;
import software.amazon.awssdk.services.apigateway.model.GetRestApisRequest;
import software.amazon.awssdk.services.apigateway.model.IntegrationType;
import software.amazon.awssdk.services.apigateway.model.PutIntegrationRequest;
import software.amazon.awssdk.services.apigateway.model.PutMethodRequest;
import software.amazon.awssdk.services.apigateway.model.Resource;
import software.amazon.awssdk.services.apigateway.model.RestApi;

@Component
public class ApiGatewayInitializer {

    private static final Logger log = LoggerFactory.getLogger(ApiGatewayInitializer.class);
    private static final String BACKEND_BASE_URL = "http://host.docker.internal:8080";
    private static final int MAX_ATTEMPTS = 10;
    private static final long RETRY_DELAY_MS = 2000;

    private final ApiGatewayClient apiGatewayClient;
    private final AwsApiGatewayProperties apiGatewayProperties;
    private final AwsLocalStackProperties localStackProperties;

    private String apiId;
    private String ordersInvokeUrl;

    public ApiGatewayInitializer(
            ApiGatewayClient apiGatewayClient,
            AwsApiGatewayProperties apiGatewayProperties,
            AwsLocalStackProperties localStackProperties
    ) {
        this.apiGatewayClient = apiGatewayClient;
        this.apiGatewayProperties = apiGatewayProperties;
        this.localStackProperties = localStackProperties;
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
                log.warn("API Gateway init attempt {}/{} failed: {}. Retrying in {}ms...",
                        attempt, MAX_ATTEMPTS, ex.getMessage(), RETRY_DELAY_MS);
                if (attempt < MAX_ATTEMPTS) {
                    try {
                        Thread.sleep(RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("Interrupted during API Gateway initialization", ie);
                    }
                }
            }
        }
        throw new IllegalStateException("API Gateway initialization failed after " + MAX_ATTEMPTS + " attempts", lastException);
    }

    private void doInitialize() {
        apiId = ensureRestApi(apiGatewayProperties.apiName());
        String rootResourceId = findResourceByPath(apiId, "/")
                .map(Resource::id)
                .orElseThrow(() -> new IllegalStateException("API Gateway root resource not found"));

        String ordersResourceId = ensureResource(apiId, rootResourceId, "/orders", "orders");
        String orderIdResourceId = ensureResource(apiId, ordersResourceId, "/orders/{orderId}", "{orderId}");

        putProxyMethod(
                apiId,
                ordersResourceId,
                "POST",
                BACKEND_BASE_URL + "/api/orders",
                Map.of(),
                Map.of());
        putProxyMethod(
                apiId,
                ordersResourceId,
                "GET",
                BACKEND_BASE_URL + "/api/orders",
                Map.of(),
                Map.of());
        putProxyMethod(
                apiId,
                orderIdResourceId,
                "GET",
                BACKEND_BASE_URL + "/api/orders/{orderId}",
                Map.of("method.request.path.orderId", true),
                Map.of("integration.request.path.orderId", "method.request.path.orderId"));

        apiGatewayClient.createDeployment(CreateDeploymentRequest.builder()
                .restApiId(apiId)
                .stageName(apiGatewayProperties.stageName())
                .build());

        ordersInvokeUrl = buildOrdersInvokeUrl(apiId, apiGatewayProperties.stageName());
        log.info("API Gateway invoke URL: {}", ordersInvokeUrl);
    }

    public String apiId() {
        return apiId;
    }

    public String ordersInvokeUrl() {
        return ordersInvokeUrl;
    }

    private String ensureRestApi(String apiName) {
        String position = null;
        do {
            var response = apiGatewayClient.getRestApis(GetRestApisRequest.builder()
                    .limit(500)
                    .position(position)
                    .build());

            Optional<RestApi> existing = response.items().stream()
                    .filter(restApi -> apiName.equals(restApi.name()))
                    .findFirst();
            if (existing.isPresent()) {
                return existing.get().id();
            }
            position = response.position();
        } while (position != null);

        return apiGatewayClient.createRestApi(CreateRestApiRequest.builder()
                        .name(apiName)
                        .build())
                .id();
    }

    private String ensureResource(String restApiId, String parentId, String path, String pathPart) {
        Optional<Resource> existing = findResourceByPath(restApiId, path);
        if (existing.isPresent()) {
            return existing.get().id();
        }

        return apiGatewayClient.createResource(CreateResourceRequest.builder()
                        .restApiId(restApiId)
                        .parentId(parentId)
                        .pathPart(pathPart)
                        .build())
                .id();
    }

    private Optional<Resource> findResourceByPath(String restApiId, String path) {
        String position = null;
        do {
            var response = apiGatewayClient.getResources(GetResourcesRequest.builder()
                    .restApiId(restApiId)
                    .limit(500)
                    .position(position)
                    .build());

            Optional<Resource> match = response.items().stream()
                    .filter(resource -> path.equals(resource.path()))
                    .findFirst();
            if (match.isPresent()) {
                return match;
            }
            position = response.position();
        } while (position != null);

        return Optional.empty();
    }

    private void putProxyMethod(
            String restApiId,
            String resourceId,
            String method,
            String uri,
            Map<String, Boolean> methodRequestParameters,
            Map<String, String> integrationRequestParameters
    ) {
        Resource resource = findResourceById(restApiId, resourceId)
                .orElseThrow(() -> new IllegalStateException("API Gateway resource not found: " + resourceId));
        if (resource.resourceMethods() == null || !resource.resourceMethods().containsKey(method)) {
            apiGatewayClient.putMethod(PutMethodRequest.builder()
                    .restApiId(restApiId)
                    .resourceId(resourceId)
                    .httpMethod(method)
                    .authorizationType("NONE")
                    .requestParameters(methodRequestParameters)
                    .build());
        }

        apiGatewayClient.putIntegration(PutIntegrationRequest.builder()
                .restApiId(restApiId)
                .resourceId(resourceId)
                .httpMethod(method)
                .integrationHttpMethod(method)
                .type(IntegrationType.HTTP_PROXY)
                .uri(uri)
                .requestParameters(integrationRequestParameters)
                .build());
    }

    private Optional<Resource> findResourceById(String restApiId, String resourceId) {
        String position = null;
        do {
            var response = apiGatewayClient.getResources(GetResourcesRequest.builder()
                    .restApiId(restApiId)
                    .limit(500)
                    .position(position)
                    .build());

            Optional<Resource> match = response.items().stream()
                    .filter(resource -> resourceId.equals(resource.id()))
                    .findFirst();
            if (match.isPresent()) {
                return match;
            }
            position = response.position();
        } while (position != null);

        return Optional.empty();
    }

    private String buildOrdersInvokeUrl(String restApiId, String stageName) {
        String endpoint = localStackProperties.endpoint();
        if (endpoint.endsWith("/")) {
            endpoint = endpoint.substring(0, endpoint.length() - 1);
        }
        return endpoint + "/restapis/" + restApiId + "/" + stageName + "/_user_request_/orders";
    }
}
