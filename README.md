# YallaPay SDK for Java

An unofficial, community-maintained Java SDK for the YallaPay Sudan payment gateway API. It is not made or supported
by YallaPay; for account, API key and payment questions, contact YallaPay.

## Installation

### Option 1: GitHub Packages (Recommended)

Add the GitHub Packages repository to your `pom.xml`:

```xml
<repositories>
    <repository>
        <id>github</id>
        <name>GitHub Hamednallah Apache Maven Packages</name>
        <url>https://maven.pkg.github.com/Hamednallah/yallapay-java-sdk</url>
        <releases>
            <enabled>true</enabled>
        </releases>
        <snapshots>
            <enabled>true</enabled>
        </snapshots>
    </repository>
</repositories>

<dependency>
    <groupId>com.yallapaysudan</groupId>
    <artifactId>yallapay-sdk</artifactId>
    <version>1.0.1</version>
</dependency>
```

Create a GitHub Personal Access Token with `read:packages` permission and add to `~/.m2/settings.xml`:

```xml
<settings>
  <servers>
    <server>
      <id>github</id>
      <username>YOUR_GITHUB_USERNAME</username>
      <password>YOUR_GITHUB_PAT</password>
    </server>
  </servers>
</settings>
```

### Option 2: JitPack

Add to your `pom.xml`:

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.Hamednallah</groupId>
    <artifactId>yallapay-java-sdk</artifactId>
    <version>v1.0.1</version>
</dependency>
```

### Option 3: Clone and Build Locally

```bash
git clone https://github.com/Hamednallah/yallapay-java-sdk.git
cd yallapay-java-sdk
mvn clean install
```

## Usage

### Initialize the Client

```java
import com.yallapaysudan.sdk.YallaPayClient;

YallaPayClient client = new YallaPayClient(System.getenv("YALLAPAY_API_KEY"));
```

For another base URL or timeout, use `new YallaPayClient(apiKey, baseUrl, 10, TimeUnit.SECONDS)`.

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

A create call is sent **once** and never retried. After a timeout, a lost connection or a 5xx the link may already
exist, so look the order up (`getPaymentStatus` or the YallaPay dashboard) before creating another.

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
        request.getHeader("YallaPay-TimeStamp"),
        "your_webhook_secret"
    );
    if (valid) {
        // Process webhook
    }
} catch (SignatureException e) {
    // Invalid signature
}
```

The four-argument `verifyWebhook` also rejects a `YallaPay-TimeStamp` older or newer than 5 minutes, as YallaPay
recommends. YallaPay retries a webhook until your endpoint answers 2xx, for up to 24 hours, so the same event can arrive
more than once: process it idempotently, keyed on `clientReferenceId`.

## Gateway rules

From [YallaPay's documentation](https://yallapaysudan.com/en/docs/web-checkout): amounts are whole SDG, at least 1,000.
`description` is required. Leave a redirect URL unset to use the one in your dashboard. YallaPay issues separate test
and live credentials; the SDK does not document a test base URL because YallaPay does not publish one.

## Async Operations

All methods have async variants using `CompletableFuture`:

```java
client.createPaymentLinkAsync(request)
    .thenAccept(response -> System.out.println(response.getPaymentUrl()));
```

## Error Handling

| Exception | When |
|---|---|
| `ApiException` | The gateway rejected the call, answered with an error code, or could not be reached (`getHttpStatusCode()` is 0) |
| `SignatureException` | A webhook has a wrong or missing signature |
| `CallNotPermittedException` (Resilience4j) | The circuit breaker is open |
| `RequestNotPermitted` (Resilience4j) | No free slot under the rate limit within 5 seconds |

The first two extend `YallaPayException`. All are unchecked. Async calls complete exceptionally with the same causes and run on
the common `ForkJoinPool`.

## Configuration

| Setting | Value |
|---|---|
| Base URL | `https://gateway.yallapaysudan.com/api/v1/gateway` |
| Timeout | 30 seconds |
| Retry | `getPaymentStatus` only: up to 3 attempts, exponential backoff with jitter from 500 ms, on network errors, 429 and 5xx |
| Circuit breaker | Opens for 60 seconds when half of the last 100 calls failed. Rejected requests (4xx except 429) are not failures |
| Redirects | Not followed |
| Rate limit | 10 calls per second |

`client.getMeterRegistry()` returns the Micrometer registry with the circuit breaker, retry and rate limiter metrics.

## Security

- The SDK never logs the API key, request bodies or payment URLs. If you pass your own `OkHttpClient`, keep header and
  body logging off.
- Verify every webhook with `verifyWebhook` on the raw request bytes, before parsing them.
- Keep the API key in an environment variable or a secret manager.

## License

Apache License 2.0

## Releasing

Set the version in `pom.xml`, then push a matching tag. The release workflow runs the tests, publishes to GitHub Packages
and attaches the JARs to a GitHub release.

```bash
git tag -a v1.0.1 -m "Release 1.0.1"
git push origin v1.0.1
```

Changes per version are in [CHANGELOG.md](CHANGELOG.md).

## Contributing

Contributions are welcome! Please:

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Ensure tests pass: `mvn clean test`
5. Submit a pull request

## Support

For issues, questions, or suggestions, please [open an issue](https://github.com/Hamednallah/yallapay-java-sdk/issues) on GitHub.

Report a security problem in this SDK privately through
[GitHub security advisories](https://github.com/Hamednallah/yallapay-java-sdk/security/advisories/new), not in a public issue.
