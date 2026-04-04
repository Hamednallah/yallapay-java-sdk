# YallaPay SDK for Java

A Java SDK for integrating with YallaPay Sudan payment gateway API.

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
    <version>1.0.0</version>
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

### Option 2: JitPack (Zero Configuration)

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
    <version>v1.0.0</version>
</dependency>
```

### Option 3: Clone and Build Locally

```bash
git clone https://github.com/Hamednallah/yallapay-java-sdk.git
cd yallapay-java-sdk
mvn clean install
```

### Option 4: Maven Central (Coming Soon)

The SDK will be published to Maven Central Repository. Check back for updates!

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

## Release Notes

### v1.0.0 (2026-04-04)

- Initial release with full production-ready features
- Circuit breaker and retry mechanism via Resilience4j
- Metrics collection via Micrometer
- Comprehensive logging with SLF4J
- Static analysis and security checks
- Full test coverage with JUnit 5 and Mockito
- Async support with CompletableFuture

## Publishing

### Creating a Release

To create a new release:

```bash
# Tag the release
git tag -a v1.0.1 -m "Release version 1.0.1"

# Push the tag
git push origin v1.0.1
```

The GitHub Actions release workflow will automatically:
1. Build and package the SDK
2. Publish to GitHub Packages
3. Create a GitHub Release with JAR artifacts

### Publishing to Maven Central

For future Maven Central publishing:

1. Register at [Central Portal](https://central.sonatype.org/register/central-portal/)
2. Verify your namespace
3. Generate a portal token
4. Update `~/.m2/settings.xml` with Central credentials
5. Use the `central-publishing-maven-plugin` to deploy

## Contributing

Contributions are welcome! Please:

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Ensure tests pass: `mvn clean test`
5. Submit a pull request

## Support

For issues, questions, or suggestions, please [open an issue](https://github.com/Hamednallah/yallapay-java-sdk/issues) on GitHub.

For security vulnerabilities, please email: dev@yallapaysudan.com

## Roadmap

- [ ] Maven Central publishing
- [ ] Multi-tenancy support
- [ ] Fluent builders for requests
- [ ] Configuration injection (properties files)
- [ ] Reactive streams support
- [ ] Additional payment methods integration