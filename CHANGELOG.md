# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.1] - Unreleased

### Security
- The API key, request bodies and payment URLs are no longer written to the logs.
- Redirects are not followed, so payment data stays with the configured gateway.
- `verifyWebhook` rejects a missing body or signature with a `SignatureException`.

### Fixed
- Creating a payment or subscription link is sent once. It was retried after any error, which could create the link twice.
- `getPaymentStatus` retries only network errors, 429 and 5xx, with exponential backoff and jitter.
- Rejected requests (4xx except 429) no longer count as circuit breaker failures.
- A connection lost while reading the answer is reported as a network failure (status 0).
- The rate limit is 10 calls per second, as documented. It had no effect before.
- New fields in a gateway response no longer fail the call.
- Unset fields are left out of requests, so an unset redirect URL falls back to the dashboard value.
- Async calls fail with the SDK exception as the direct cause, without an extra `RuntimeException`.
- The release workflow runs the tests and can publish.

### Added
- `verifyWebhook(body, signature, timestamp, secret)` checks the `YallaPay-TimeStamp` header against a 5 minute window, as YallaPay's documentation recommends.
- `YallaPayClient(String apiKey)`, which the README already described.
- `getMeterRegistry()`.

### Changed
- Jackson 2.18.13.

### Removed
- The `logging-interceptor` dependency.
- Logback as a runtime dependency. The SDK logs through SLF4J; the application picks the backend.

## [1.0.0] - 2026-04-04

The tag does not compile and its release run failed. Use 1.0.1.

### Added
- Payment links (one-time and subscriptions), payment status, webhook signature verification
- Async methods using CompletableFuture
- Circuit breaker, retry and rate limiter (Resilience4j), metrics (Micrometer)
