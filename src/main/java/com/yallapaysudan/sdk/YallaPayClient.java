package com.yallapaysudan.sdk;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.yallapaysudan.sdk.model.*;
import okhttp3.*;
import okhttp3.logging.HttpLoggingInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedRetryMetrics;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedRateLimiterMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client for interacting with YallaPay Sudan payment gateway API.
 */
public class YallaPayClient {

    private static final String GENERATE_PAYMENT_LINK = "/generatePaymentLink";
    private static final String GENERATE_SUBSCRIPTION_LINK = "/generateSubscriptionPaymentLink";
    private static final String GET_PAYMENT_STATUS = "/getPaymentStatus";

    private static final Logger logger = LoggerFactory.getLogger(YallaPayClient.class);

    private final String apiKey;
    private final String baseUrl;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;
    private final RateLimiter rateLimiter;
    private final MeterRegistry meterRegistry;
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;

    /**
     * Constructor with custom HTTP client (for testing).
     * @param apiKey API key
     * @param baseUrl Base URL
     * @param httpClient HTTP client instance
     */
    public YallaPayClient(String apiKey, String baseUrl, OkHttpClient httpClient) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.objectMapper = new ObjectMapper();
        this.httpClient = httpClient.newBuilder().build();

        // Initialize resilience components
        CircuitBreakerRegistry circuitBreakerRegistry = CircuitBreakerRegistry.ofDefaults();
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker("yallapay");
        RetryRegistry retryRegistry = RetryRegistry.ofDefaults();
        this.retry = retryRegistry.retry("yallapay");
        RateLimiterRegistry rateLimiterRegistry = RateLimiterRegistry.ofDefaults();
        this.rateLimiter = rateLimiterRegistry.rateLimiter("yallapay");
        this.meterRegistry = new SimpleMeterRegistry();

        // Bind metrics
        TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(circuitBreakerRegistry).bindTo(meterRegistry);
        TaggedRetryMetrics.ofRetryRegistry(retryRegistry).bindTo(meterRegistry);
        TaggedRateLimiterMetrics.ofRateLimiterRegistry(rateLimiterRegistry).bindTo(meterRegistry);
    }

    /**
     * Constructor with custom base URL and timeout.
     * @param apiKey API key
     * @param baseUrl Base URL for API
     * @param timeout Timeout duration
     * @param timeUnit Timeout unit
     */
    public YallaPayClient(String apiKey, String baseUrl, long timeout, TimeUnit timeUnit) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.objectMapper = new ObjectMapper();

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectTimeout(timeout, timeUnit)
                .readTimeout(timeout, timeUnit)
                .writeTimeout(timeout, timeUnit)
                .connectionPool(new ConnectionPool(10, 5, TimeUnit.MINUTES));

        // Add logging interceptor for debugging (optional)
        HttpLoggingInterceptor logging = new HttpLoggingInterceptor();
        logging.setLevel(HttpLoggingInterceptor.Level.BODY);
        builder.addInterceptor(logging);

        this.httpClient = builder.build();

        // Initialize resilience components
        CircuitBreakerRegistry circuitBreakerRegistry = CircuitBreakerRegistry.ofDefaults();
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker("yallapay");
        RetryRegistry retryRegistry = RetryRegistry.ofDefaults();
        this.retry = retryRegistry.retry("yallapay");
        RateLimiterRegistry rateLimiterRegistry = RateLimiterRegistry.ofDefaults();
        this.rateLimiter = rateLimiterRegistry.rateLimiter("yallapay");
        this.meterRegistry = new SimpleMeterRegistry();

        // Bind metrics
        TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(circuitBreakerRegistry).bindTo(meterRegistry);
        TaggedRetryMetrics.ofRetryRegistry(retryRegistry).bindTo(meterRegistry);
        TaggedRateLimiterMetrics.ofRateLimiterRegistry(rateLimiterRegistry).bindTo(meterRegistry);
    }

    /**
     * Creates a one-time payment link synchronously.
     * @param request Payment link request containing amount, success/failure URLs, and order details
     * @return Payment link response with payment URL and transaction details
     * @throws YallaPayException on API errors, network failures, or circuit breaker open
     */
    public PaymentLinkResponse createPaymentLink(PaymentLinkRequest request) throws YallaPayException {
        logger.info("Creating payment link for amount: {}", request.getAmount());
        Supplier<PaymentLinkResponse> supplier = () -> {
            try {
                String json = objectMapper.writeValueAsString(request);
                Request httpRequest = buildPostRequest(GENERATE_PAYMENT_LINK, json);
                Response response = httpClient.newCall(httpRequest).execute();
                return handleResponse(response, PaymentLinkResponse.class);
            } catch (IOException e) {
                logger.warn("Failed to create payment link: {}", e.getMessage());
                throw new ApiException("Failed to create payment link", e, 0);
            }
        };
        supplier = Retry.decorateSupplier(retry, supplier);
        supplier = CircuitBreaker.decorateSupplier(circuitBreaker, supplier);
        supplier = RateLimiter.decorateSupplier(rateLimiter, supplier);
        PaymentLinkResponse result = supplier.get();
        logger.info("Payment link created successfully: {}", result.getPaymentUrl());
        return result;
    }

    /**
     * Creates a one-time payment link asynchronously.
     * @param request Payment link request
     * @return CompletableFuture of payment link response
     */
    public CompletableFuture<PaymentLinkResponse> createPaymentLinkAsync(PaymentLinkRequest request) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return createPaymentLink(request);
            } catch (YallaPayException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * Creates a subscription payment link synchronously.
     * @param request Payment link request with subscription config
     * @return Payment link response
     * @throws YallaPayException on error
     */
    public PaymentLinkResponse createSubscriptionLink(PaymentLinkRequest request) throws YallaPayException {
        logger.info("Creating subscription link for amount: {}", request.getAmount());
        Supplier<PaymentLinkResponse> supplier = () -> {
            try {
                String json = objectMapper.writeValueAsString(request);
                Request httpRequest = buildPostRequest(GENERATE_SUBSCRIPTION_LINK, json);
                Response response = httpClient.newCall(httpRequest).execute();
                return handleResponse(response, PaymentLinkResponse.class);
            } catch (IOException e) {
                logger.warn("Failed to create subscription link: {}", e.getMessage());
                throw new ApiException("Failed to create subscription link", e, 0);
            }
        };
        supplier = Retry.decorateSupplier(retry, supplier);
        supplier = CircuitBreaker.decorateSupplier(circuitBreaker, supplier);
        supplier = RateLimiter.decorateSupplier(rateLimiter, supplier);
        PaymentLinkResponse result = supplier.get();
        logger.info("Subscription link created successfully: {}", result.getPaymentUrl());
        return result;
    }

    /**
     * Creates a subscription payment link asynchronously.
     * @param request Payment link request
     * @return CompletableFuture of payment link response
     */
    public CompletableFuture<PaymentLinkResponse> createSubscriptionLinkAsync(PaymentLinkRequest request) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return createSubscriptionLink(request);
            } catch (YallaPayException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * Gets payment status synchronously.
     * @param clientReferenceId Client reference ID
     * @param transactionDate Transaction date (YYYY-MM-DD)
     * @return Payment status response
     * @throws YallaPayException on error
     */
    public PaymentStatusResponse getPaymentStatus(String clientReferenceId, String transactionDate) throws YallaPayException {
        logger.info("Getting payment status for clientReferenceId: {}", clientReferenceId);
        Supplier<PaymentStatusResponse> supplier = () -> {
            PaymentStatusRequest request = new PaymentStatusRequest(clientReferenceId, transactionDate);
            try {
                String json = objectMapper.writeValueAsString(request);
                Request httpRequest = buildPostRequest(GET_PAYMENT_STATUS, json);
                Response response = httpClient.newCall(httpRequest).execute();
                return handleResponse(response, PaymentStatusResponse.class);
            } catch (IOException e) {
                logger.warn("Failed to get payment status: {}", e.getMessage());
                throw new ApiException("Failed to get payment status", e, 0);
            }
        };
        supplier = Retry.decorateSupplier(retry, supplier);
        supplier = CircuitBreaker.decorateSupplier(circuitBreaker, supplier);
        supplier = RateLimiter.decorateSupplier(rateLimiter, supplier);
        PaymentStatusResponse result = supplier.get();
        logger.info("Payment status retrieved: {}", result.getStatus());
        return result;
    }

    /**
     * Gets payment status asynchronously.
     * @param clientReferenceId Client reference ID
     * @param transactionDate Transaction date
     * @return CompletableFuture of payment status response
     */
    public CompletableFuture<PaymentStatusResponse> getPaymentStatusAsync(String clientReferenceId, String transactionDate) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return getPaymentStatus(clientReferenceId, transactionDate);
            } catch (YallaPayException e) {
                throw new RuntimeException(e);
            }
        });
    }

    /**
     * Verifies webhook signature.
     * @param body Raw request body bytes
     * @param signature Signature from header
     * @param secret Webhook secret
     * @return true if valid
     * @throws SignatureException if invalid
     */
    public static boolean verifyWebhook(byte[] body, String signature, String secret) throws SignatureException {
        logger.debug("Verifying webhook signature");
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            hmac.init(keySpec);
            byte[] computed = hmac.doFinal(body);
            String expected = bytesToHex(computed);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8))) {
                logger.warn("Webhook signature verification failed");
                throw new SignatureException("Invalid webhook signature");
            }
            logger.debug("Webhook signature verified successfully");
            return true;
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            logger.error("Failed to verify webhook signature: {}", e.getMessage());
            throw new SignatureException("Failed to verify signature", e);
        }
    }

    private Request buildPostRequest(String endpoint, String json) {
        return new Request.Builder()
                .url(baseUrl + endpoint)
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(json, MediaType.get("application/json")))
                .build();
    }

    private <T> T handleResponse(Response response, Class<T> clazz) throws YallaPayException {
        try {
            if (!response.isSuccessful()) {
                logger.warn("HTTP error response: {} {}", response.code(), response.message());
                throw new ApiException("HTTP error: " + response.code() + " " + response.message(), response.code());
            }
            ResponseBody responseBody = response.body();
            if (responseBody == null) {
                logger.error("Empty response body received from API");
                throw new ApiException("Empty response body", response.code());
            }
            String body = responseBody.string();
            T result = objectMapper.readValue(body, clazz);
            // Check responseCode if applicable
            if (result instanceof PaymentLinkResponse) {
                PaymentLinkResponse plr = (PaymentLinkResponse) result;
                if (!"0".equals(plr.getResponseCode())) {
                    logger.warn("API error in response: {}", plr.getResponseMessage());
                    throw new ApiException("API error: " + plr.getResponseMessage(), 200);
                }
            }
            return result;
        } catch (IOException e) {
            logger.error("Failed to parse response: {}", e.getMessage());
            throw new ApiException("Failed to parse response", e, response.code());
        } finally {
            response.close();
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}