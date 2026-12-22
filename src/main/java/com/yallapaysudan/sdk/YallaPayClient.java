package com.yallapaysudan.sdk;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yallapaysudan.sdk.model.*;
import okhttp3.*;
import okio.BufferedSink;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedRetryMetrics;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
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

    private static final String DEFAULT_BASE_URL = "https://gateway.yallapaysudan.com/api/v1/gateway";
    private static final long DEFAULT_TIMEOUT_SECONDS = 30;
    private static final int MAX_ATTEMPTS = 3;
    private static final long FIRST_RETRY_MILLIS = 500;
    private static final int CALLS_PER_SECOND = 10;
    private static final long WEBHOOK_MAX_AGE_MILLIS = TimeUnit.MINUTES.toMillis(5);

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
     * Client for the live gateway with a 30 second timeout.
     * @param apiKey API key
     */
    public YallaPayClient(String apiKey) {
        this(apiKey, DEFAULT_BASE_URL, DEFAULT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    /**
     * Constructor with custom base URL and timeout.
     * @param apiKey API key
     * @param baseUrl Base URL for API
     * @param timeout Timeout duration
     * @param timeUnit Timeout unit
     */
    public YallaPayClient(String apiKey, String baseUrl, long timeout, TimeUnit timeUnit) {
        this(apiKey, baseUrl, new OkHttpClient.Builder()
                .connectTimeout(timeout, timeUnit)
                .readTimeout(timeout, timeUnit)
                .writeTimeout(timeout, timeUnit)
                .connectionPool(new ConnectionPool(10, 5, TimeUnit.MINUTES))
                .build());
    }

    /**
     * Constructor with custom HTTP client. Redirects are switched off on it. An interceptor that logs headers
     * will log the API key.
     * @param apiKey API key
     * @param baseUrl Base URL
     * @param httpClient HTTP client instance
     */
    public YallaPayClient(String apiKey, String baseUrl, OkHttpClient httpClient) {
        this.apiKey = Objects.requireNonNull(apiKey, "apiKey");
        this.baseUrl = baseUrl;
        // Parse errors quote the response, which holds the payment URL, unless the source is left out.
        this.objectMapper = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .disable(JsonParser.Feature.INCLUDE_SOURCE_IN_LOCATION)
                // An unset redirect URL must be left out so the gateway uses the dashboard default.
                .setSerializationInclusion(JsonInclude.Include.NON_NULL);
        // A redirect would send the payment data to another address.
        this.httpClient = httpClient.newBuilder().followRedirects(false).followSslRedirects(false).build();

        CircuitBreakerRegistry circuitBreakerRegistry = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .recordException(YallaPayClient::isGatewayFault)
                .build());
        this.circuitBreaker = circuitBreakerRegistry.circuitBreaker("yallapay");
        RetryRegistry retryRegistry = RetryRegistry.of(RetryConfig.custom()
                .maxAttempts(MAX_ATTEMPTS)
                .intervalFunction(IntervalFunction.ofExponentialRandomBackoff(FIRST_RETRY_MILLIS, 2.0))
                .retryOnException(YallaPayClient::isGatewayFault)
                .build());
        this.retry = retryRegistry.retry("yallapay");
        RateLimiterRegistry rateLimiterRegistry = RateLimiterRegistry.of(RateLimiterConfig.custom()
                .limitForPeriod(CALLS_PER_SECOND)
                .limitRefreshPeriod(Duration.ofSeconds(1))
                .build());
        this.rateLimiter = rateLimiterRegistry.rateLimiter("yallapay");
        this.meterRegistry = new SimpleMeterRegistry();

        // Bind metrics
        TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(circuitBreakerRegistry).bindTo(meterRegistry);
        TaggedRetryMetrics.ofRetryRegistry(retryRegistry).bindTo(meterRegistry);
        TaggedRateLimiterMetrics.ofRateLimiterRegistry(rateLimiterRegistry).bindTo(meterRegistry);
    }

    /**
     * Circuit breaker, retry and rate limiter metrics.
     * @return registry that holds this client's metrics
     */
    public MeterRegistry getMeterRegistry() {
        return meterRegistry;
    }

    /**
     * Creates a one-time payment link synchronously.
     * <p>Sent once and never retried: after a timeout, a lost connection or a 5xx the
     * link may exist. Look the order up before creating another.
     * @param request Payment link request containing amount, success/failure URLs, and order details
     * @return Payment link response with payment URL and transaction details
     * @throws YallaPayException on API errors or network failures
     */
    public PaymentLinkResponse createPaymentLink(PaymentLinkRequest request) throws YallaPayException {
        logger.info("Creating payment link for clientReferenceId: {}", request.getClientReferenceId());
        return call(GENERATE_PAYMENT_LINK, request, PaymentLinkResponse.class, false);
    }

    /**
     * Creates a one-time payment link asynchronously.
     * @param request Payment link request
     * @return CompletableFuture of payment link response
     */
    public CompletableFuture<PaymentLinkResponse> createPaymentLinkAsync(PaymentLinkRequest request) {
        return CompletableFuture.supplyAsync(() -> createPaymentLink(request));
    }

    /**
     * Creates a subscription payment link synchronously.
     * <p>Sent once and never retried: after a timeout, a lost connection or a 5xx the
     * link may exist. Look the order up before creating another.
     * @param request Payment link request with subscription config
     * @return Payment link response
     * @throws YallaPayException on error
     */
    public PaymentLinkResponse createSubscriptionLink(PaymentLinkRequest request) throws YallaPayException {
        logger.info("Creating subscription link for clientReferenceId: {}", request.getClientReferenceId());
        return call(GENERATE_SUBSCRIPTION_LINK, request, PaymentLinkResponse.class, false);
    }

    /**
     * Creates a subscription payment link asynchronously.
     * @param request Payment link request
     * @return CompletableFuture of payment link response
     */
    public CompletableFuture<PaymentLinkResponse> createSubscriptionLinkAsync(PaymentLinkRequest request) {
        return CompletableFuture.supplyAsync(() -> createSubscriptionLink(request));
    }

    /**
     * Gets payment status synchronously. Up to 3 attempts on network errors, 429 and 5xx.
     * @param clientReferenceId Client reference ID
     * @param transactionDate Transaction date (YYYY-MM-DD)
     * @return Payment status response
     * @throws YallaPayException on error
     */
    public PaymentStatusResponse getPaymentStatus(String clientReferenceId, String transactionDate) throws YallaPayException {
        logger.info("Getting payment status for clientReferenceId: {}", clientReferenceId);
        return call(GET_PAYMENT_STATUS, new PaymentStatusRequest(clientReferenceId, transactionDate),
                PaymentStatusResponse.class, true);
    }

    /**
     * Gets payment status asynchronously.
     * @param clientReferenceId Client reference ID
     * @param transactionDate Transaction date
     * @return CompletableFuture of payment status response
     */
    public CompletableFuture<PaymentStatusResponse> getPaymentStatusAsync(String clientReferenceId, String transactionDate) {
        return CompletableFuture.supplyAsync(() -> getPaymentStatus(clientReferenceId, transactionDate));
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
        if (body == null || signature == null) {
            throw new SignatureException("Webhook body or signature is missing");
        }
        logger.debug("Verifying webhook signature");
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            hmac.init(keySpec);
            byte[] computed = hmac.doFinal(body);
            String expected = bytesToHex(computed);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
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

    /**
     * Verifies a webhook: the signature, then the YallaPay-TimeStamp header against a 5 minute window, as YallaPay
     * recommends against replayed requests. The timestamp is not part of the signature.
     * @param body Raw request body bytes
     * @param signature YallaPay-Signature header
     * @param timestamp YallaPay-TimeStamp header, in milliseconds or seconds since the epoch
     * @param secret Webhook secret
     * @return true if valid
     * @throws SignatureException if the signature is wrong or the timestamp is missing or outside the window
     */
    public static boolean verifyWebhook(byte[] body, String signature, String timestamp, String secret)
            throws SignatureException {
        return verifyWebhook(body, signature, timestamp, secret, System.currentTimeMillis());
    }

    static boolean verifyWebhook(byte[] body, String signature, String timestamp, String secret, long nowMillis) {
        verifyWebhook(body, signature, secret);
        if (timestamp == null || !timestamp.trim().matches("\\d{1,15}")) {
            throw new SignatureException("Webhook timestamp is missing or not a number");
        }
        long sent = Long.parseLong(timestamp.trim());
        // shortcut: the docs do not give the unit; ten digits or fewer is read as seconds.
        long sentMillis = timestamp.trim().length() <= 10 ? sent * 1000 : sent;
        if (Math.abs(nowMillis - sentMillis) > WEBHOOK_MAX_AGE_MILLIS) {
            throw new SignatureException("Webhook timestamp is outside the 5 minute window");
        }
        return true;
    }

    private <T> T call(String endpoint, Object payload, Class<T> responseType, boolean safeToRepeat) {
        Request request = buildPostRequest(endpoint, toJson(payload));
        Supplier<T> supplier = () -> {
            try {
                return handleResponse(httpClient.newCall(request).execute(), responseType);
            } catch (IOException e) {
                logger.warn("Request to {} failed: {}", endpoint, e.getMessage());
                throw new ApiException("Request to " + endpoint + " failed", e, 0);
            }
        };
        if (safeToRepeat) {
            supplier = Retry.decorateSupplier(retry, supplier);
        }
        supplier = CircuitBreaker.decorateSupplier(circuitBreaker, supplier);
        return RateLimiter.decorateSupplier(rateLimiter, supplier).get();
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (IOException e) {
            throw new YallaPayException("Could not serialize the request", e);
        }
    }

    /** Network failure (status 0), throttling or a 5xx. A rejected request is the caller's error. */
    private static boolean isGatewayFault(Throwable error) {
        if (!(error instanceof ApiException)) {
            return false;
        }
        int status = ((ApiException) error).getHttpStatusCode();
        return status == 0 || status == 429 || status >= 500;
    }

    private Request buildPostRequest(String endpoint, String json) {
        return new Request.Builder()
                .url(baseUrl + endpoint)
                .addHeader("Authorization", "Bearer " + apiKey)
                .addHeader("Content-Type", "application/json")
                .post(new SingleUseBody(json))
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
            String body = readBody(responseBody);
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

    /** A connection lost halfway through the answer is a network failure, not a bad answer. */
    private static String readBody(ResponseBody body) {
        try {
            return body.string();
        } catch (IOException e) {
            throw new ApiException("Connection lost while reading the response", e, 0);
        }
    }

    /** OkHttp resends an ordinary body by itself, for example on 503 with Retry-After: 0. */
    private static final class SingleUseBody extends RequestBody {
        private final byte[] json;

        SingleUseBody(String json) {
            this.json = json.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public MediaType contentType() {
            return MediaType.get("application/json");
        }

        @Override
        public long contentLength() {
            return json.length;
        }

        @Override
        public boolean isOneShot() {
            return true;
        }

        @Override
        public void writeTo(BufferedSink sink) throws IOException {
            sink.write(json);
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
