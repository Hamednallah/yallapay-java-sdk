# YallaPay SDK for Java

A Java SDK for integrating with YallaPay Sudan payment gateway API.

## Installation

Add the following dependency to your `pom.xml`:

```xml
<dependency>
    <groupId>com.yallapaysudan</groupId>
    <artifactId>yallapay-sdk</artifactId>
    <version>1.0.0</version>
</dependency>
```

## Usage

### Initialize the Client

```java
import com.yallapaysudan.sdk.YallaPayClient;

YallaPayClient client = new YallaPayClient("your_api_key_here");
```

### Create a Payment Link

```java
import com.yallapaysudan.sdk.model.PaymentLinkRequest;
import com.yallapaysudan.sdk.model.PaymentLinkResponse;

PaymentLinkRequest request = new PaymentLinkRequest(
    1500, // amount in SDG
    "https://yourapp.com/success",
    "https://yourapp.com/failure",
    "order_123",
    "Test Payment"
);

PaymentLinkResponse response = client.createPaymentLink(request);
System.out.println("Payment URL: " + response.getPaymentUrl());
```

### Create a Subscription Link

```java
import com.yallapaysudan.sdk.model.SubscriptionConfiguration;

PaymentLinkRequest request = new PaymentLinkRequest(
    1500,
    "https://yourapp.com/success",
    "https://yourapp.com/failure",
    "sub_123",
    "Monthly Subscription"
);

SubscriptionConfiguration config = new SubscriptionConfiguration(
    SubscriptionConfiguration.Interval.MONTH,
    1, // every 1 month
    12 // for 12 months
);
request.setSubscriptionConfiguration(config);

PaymentLinkResponse response = client.createSubscriptionLink(request);
```

### Query Payment Status

```java
import com.yallapaysudan.sdk.model.PaymentStatusResponse;

PaymentStatusResponse status = client.getPaymentStatus("order_123", "2026-04-03");
System.out.println("Status: " + status.getStatus());
```

### Verify Webhook Signature

```java
import com.yallapaysudan.sdk.SignatureException;

try {
    boolean valid = YallaPayClient.verifyWebhook(
        requestBodyBytes,
        request.getHeader("YallaPay-Signature"),
        "your_webhook_secret"
    );
    if (valid) {
        // Process webhook
    }
} catch (SignatureException e) {
    // Invalid signature
}
```

## Async Operations

All methods have async variants using `CompletableFuture`:

```java
client.createPaymentLinkAsync(request)
    .thenAccept(response -> System.out.println(response.getPaymentUrl()));
```

## Error Handling

All methods throw `YallaPayException` or its subclasses (`ApiException`, `SignatureException`) on errors.

## Configuration

- **Base URL**: Defaults to `https://gateway.yallapaysudan.com/api/v1/gateway`
- **Timeouts**: 30 seconds by default
- **Circuit Breaker**: Configured with default settings (failure rate threshold 50%, wait duration 60s)
- **Retries**: Configured with default settings (max attempts 3, exponential backoff)
- **Rate Limiting**: Configured with default settings (10 requests per second)
- **Metrics**: Exposed via Micrometer (circuit breaker state, retry attempts, rate limiter metrics, HTTP call metrics)

## Security

- Store API keys securely, never in code.
- Verify webhook signatures to prevent tampering.
- Use HTTPS for all communications.

## Troubleshooting

### Common Issues

**Circuit Breaker Open**: If the API is down, requests will fail fast. Check circuit breaker metrics or logs for state.

**Retries Exhausted**: After 3 failed attempts, an exception is thrown. Check network connectivity and API status.

**Invalid Signature**: Webhook verification fails. Ensure the secret matches the one configured in YallaPay dashboard.

**Timeout Errors**: Increase timeout in constructor or check API response times.

### Logging

Enable debug logging to see detailed operation logs:

```java
// Set log level to DEBUG in logback.xml or equivalent
logger.debug("Detailed logs enabled");
```

### Metrics

Access metrics via Micrometer registry:

```java
MeterRegistry registry = client.getMeterRegistry(); // If exposed
// Or integrate with your monitoring system
```

## License

Apache License 2.0