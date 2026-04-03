# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.0.0] - 2024-04-04

### Added
- Initial implementation of YallaPay SDK
- Support for creating payment links (one-time and subscriptions)
- Payment status querying
- Webhook signature verification
- Async methods using CompletableFuture
- Circuit breaker for fault tolerance (Resilience4j)
- Retry mechanism with exponential backoff
- Metrics collection via Micrometer
- Comprehensive data models
- Unit tests for core functionality
- CI/CD pipeline with GitHub Actions

### Changed
- Exception hierarchy now uses RuntimeException for better Resilience4j integration

## [Unreleased]

### Deprecated
- N/A

### Removed
- N/A

### Fixed
- N/A

### Security
- HMAC-SHA256 webhook verification