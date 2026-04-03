# Executive Summary

YallaPay Sudan offers an online payment gateway providing REST APIs for merchants to accept payments via hosted web checkout links and subscription plans. Our research finds three primary endpoints: **generatePaymentLink** (for one-time payments), **generateSubscriptionPaymentLink** (for recurring subscriptions), and **getPaymentStatus** (to query a payment’s outcome)【28†L81-L90】【29†L68-L77】. These APIs require a **Bearer** token (API key) obtained from the YallaPay dashboard【28†L89-L90】【32†L79-L82】. Webhooks can be configured for real-time payment event notifications; each webhook includes an HMAC-SHA256 signature header that the client should verify【31†L99-L103】. 

This report specifies the design of two client libraries: a **JavaScript/TypeScript npm package** and a **Java (Maven) library**. Both libraries will expose simple async methods corresponding to the above endpoints, handle authentication, and provide type-safe data models. They will include helper functions for common tasks (e.g. verifying webhook signatures). Security best practices such as TLS, signature verification, and optional IP whitelisting are emphasized【31†L99-L103】【32†L86-L95】.  

The proposed libraries will support configuration for test vs. live mode (separate API keys and endpoints as provided by YallaPay)【32†L71-L79】, and will use promises/async patterns (JS) or futures (Java) with retry/backoff on transient errors. Packaging will follow standard conventions: the npm library will be versioned semantically and published to npm Registry, and the Java library will be published as a Maven Central artifact (with GPG signing, javadoc, and sources). CI/CD pipelines (e.g. GitHub Actions) will automate testing, linting, and releases. A changelog and semantic version policy will be maintained. 

The detailed specification below tabulates the API endpoints and data models, outlines authentication and error-handling, and sketches the public API design for each library. Sample code snippets in TS/JS and Java illustrate common flows (creating a payment link, handling webhooks, querying status). A final checklist summarizes implementation and publishing steps. 

# Detailed Specifications

## API Overview

YallaPay’s public API is a REST gateway at `https://gateway.yallapaysudan.com/api/v1/gateway`. The **Authorization** header must contain the merchant’s API token as a Bearer token, e.g. `Authorization: Bearer sk_test_…`. Merchants receive *separate credentials* for **Test** and **Live** mode【32†L71-L79】. All endpoints use HTTPS and return JSON.

### Endpoints

| Feature                     | Endpoint (Path)                                       | Method | Auth        | Description                                        |
|-----------------------------|-------------------------------------------------------|--------|-------------|----------------------------------------------------|
| **Generate Payment Link**    | `POST /generatePaymentLink`                           | POST   | Bearer token【28†L89-L90】 | Create a one-time payment checkout link (Web Checkout)【28†L81-L90】. |
| **Generate Subscription**    | `POST /generateSubscriptionPaymentLink`              | POST   | Bearer token【28†L155-L163】 | Create a recurring subscription payment link【28†L150-L158】.       |
| **Get Payment Status**       | `POST /getPaymentStatus`                              | POST   | Bearer token【29†L68-L71】 | Retrieve the final status of a payment by clientReferenceId【29†L68-L77】. |
| **Webhook (configuration)**  | *N/A – configured in dashboard*                       | N/A    | N/A         | Merchants register a callback URL and secret key in their dashboard【31†L99-L103】. YallaPay sends POST events (payment status updates) to that URL. |

Each endpoint’s URL (base path) is `https://gateway.yallapaysudan.com/api/v1/gateway/{endpoint}` as shown above. Below we detail the request parameters and responses for each.

### Authentication

Integration requires using the API credentials from the YallaPay dashboard【32†L71-L79】. Pass the token as a Bearer token in the HTTP `Authorization` header for every API request【28†L89-L90】【29†L95-L102】. For example:

```
Authorization: Bearer <YOUR_API_TOKEN>
```

Use the **test token** in Test Mode and the **live token** in Live Mode as provided【32†L79-L82】. Never hard-code keys; support rotating or regenerating keys via configuration. Communications must use TLS.

### Rate Limits

_YallaPay does not publicly document rate limits._ Until official limits are known, the client library should use sensible defaults and allow configuration. For example, assume a default of ~100 requests/minute and implement exponential backoff upon HTTP 429. All retry behavior should be configurable by the integrator.

### Errors and Response Codes

Successful requests return HTTP 200 with JSON. In the Web Checkout endpoints, a `"responseCode": "0"` and `"responseMessage": "Success"` indicate success【28†L139-L145】【28†L237-L243】. Any other code or a non-2xx HTTP status should be treated as an error. In absence of documented error codes, the libraries should raise exceptions or reject promises on non-successful HTTP responses or on JSON responses with `responseCode != "0"`. The `responseMessage` can be surfaced to the user. Logging or error objects should include HTTP status and body for diagnosis.

The **getPaymentStatus** endpoint returns HTTP 200 even if the payment failed; it indicates status in the JSON field `status`. That field can be one of: `SUCCESSFUL`, `FAILED`, `CANCELLED`, `REVOKED`, or `EXPIRED`【29†L128-L136】. The client library should model these as an enum or constants (e.g. `PaymentStatus.SUCCESSFUL`). A `status` other than `SUCCESSFUL` typically indicates failure. The library should not automatically retry on these, but propagate to the integrator (for example, returning a status value that application logic can handle).

### Data Models

#### 1. `generatePaymentLink` (One-Time Payment)

- **Request Body (JSON)** – fields taken from **Web Checkout** documentation【28†L94-L102】:

  | Field                     | Type    | Description                                                             | Required |
  |---------------------------|---------|-------------------------------------------------------------------------|----------|
  | `amount`                  | number  | Amount in Sudanese Pounds (SDG) to charge (minimum 1000).               | Yes      |
  | `paymentSuccessfulRedirectUrl` | string  | URL to redirect the user after a successful payment.                    | Yes*     |
  | `paymentFailedRedirectUrl` | string  | URL to redirect the user after a failed payment.                        | Yes*     |
  | `clientReferenceId`       | string  | Merchant’s unique ID for this transaction (used in webhooks and status). | Yes      |
  | `description`             | string  | Description displayed to customer on checkout.                          | Yes      |
  | `commissionPaidByCustomer`| boolean | If `true`, transaction fees are borne by customer; if `false` (default), merchant pays. | No (default `false`) |

  \* The redirect URLs are required in the request, but if omitted the system uses defaults from the merchant dashboard【28†L97-L102】.

- **Response Body (JSON)**【28†L139-L145】:

  ```json
  {
    "responseCode": "0",
    "responseMessage": "Success",
    "currentDate": "2025-06-22",
    "currentTime": "13:25:20",
    "paymentUrl": "https://gateway.yallapaysudan.com/checkout/web/…"
  }
  ```

  | Field           | Type   | Description                                 |
  |-----------------|--------|---------------------------------------------|
  | `responseCode`  | string | `"0"` indicates success.                    |
  | `responseMessage` | string | `"Success"` (or error message on failure). |
  | `currentDate`   | string | Server date (YYYY-MM-DD).                   |
  | `currentTime`   | string | Server time (HH:MM:SS).                     |
  | `paymentUrl`    | string | URL where the customer completes payment.   |

#### 2. `generateSubscriptionPaymentLink` (Recurring Payment)

This endpoint is similar to the one-time link but includes subscription parameters【28†L165-L174】:

- **Request Body (JSON)** – includes all fields above, **plus**:

  | Field                      | Type    | Description                                                       | Required |
  |----------------------------|---------|-------------------------------------------------------------------|----------|
  | `subscriptionConfiguration`| object  | Configuration of subscription billing cycles.                     | Yes      |

  **`subscriptionConfiguration` object:**

  | Field            | Type   | Description                                        | Required |
  |------------------|--------|----------------------------------------------------|----------|
  | `interval`       | string | Billing interval unit, one of `"DAY"`, `"MONTH"`, `"YEAR"`.   | Yes      |
  | `intervalCycle`  | number | Number of intervals between each charge (e.g. 2 = every 2 intervals). | Yes      |
  | `totalCycles`    | number | Total number of billing cycles (omit or null for infinite).       | No       |

  *Example subscription request (from docs)【28†L213-L220】:*

  ```json
  {
    "amount": 1500,
    "paymentSuccessfulRedirectUrl": "https://…",
    "paymentFailedRedirectUrl": "https://…",
    "clientReferenceId": "order_12345",
    "description": "Monthly subscription",
    "commissionPaidByCustomer": false,
    "subscriptionConfiguration": {
      "interval": "MONTH",
      "intervalCycle": 1,
      "totalCycles": 12
    }
  }
  ```

- **Response Body (JSON)** – same format as the one-time payment response【28†L231-L243】:

  ```json
  {
    "responseCode": "0",
    "responseMessage": "Success",
    "currentDate": "2025-06-22",
    "currentTime": "13:25:20",
    "paymentUrl": "https://gateway.yallapaysudan.com/checkout/web/…"
  }
  ```

Both one-time and subscription calls return a `paymentUrl` which should be opened in the user’s browser (for example via redirect) to complete payment.

#### 3. `getPaymentStatus`

- **Request Body (JSON)**【29†L74-L82】:

  | Field               | Type   | Description                                   | Required |
  |---------------------|--------|-----------------------------------------------|----------|
  | `clientReferenceId` | string | The same unique ID provided when generating the payment link. | Yes |
  | `transactionDate`   | string | The date the transaction was initiated (YYYY-MM-DD format).  | Yes |

  *Example request body【29†L93-L102】:*
  ```json
  {
    "clientReferenceId": "order_12345",
    "transactionDate": "2025-12-05"
  }
  ```

- **Response Body (JSON)**【29†L115-L122】:

  ```json
  {
    "clientReferenceId": "order_12345",
    "paymentReferenceId": "01JXF7HSW41P9FCG9YN6Z094XR",
    "status": "SUCCESSFUL",
    "amount": 1500,
    "paymentDate": "2025-12-05",
    "paymentTime": "13:15:02"
  }
  ```

  | Field               | Type   | Description                                                                     |
  |---------------------|--------|---------------------------------------------------------------------------------|
  | `clientReferenceId` | string | Merchant’s reference ID (echoes request)【29†L115-L122】.                     |
  | `paymentReferenceId`| string | YallaPay’s internal payment ID.                                              |
  | `status`            | string | Final status: one of `SUCCESSFUL`, `FAILED`, `CANCELLED`, `REVOKED`, `EXPIRED`【29†L128-L136】. |
  | `amount`            | number | Amount (SDG) of the payment (as requested).                                    |
  | `paymentDate`       | string | Date of payment (YYYY-MM-DD).                                                 |
  | `paymentTime`       | string | Time of payment (HH:MM:SS).                                                   |

  Status meanings are as documented【29†L128-L136】:

  - `SUCCESSFUL`: payment completed successfully.
  - `FAILED`: payment attempt failed (e.g. insufficient funds).
  - `CANCELLED`: user cancelled the payment.
  - `REVOKED`: authorization was revoked by bank/customer.
  - `EXPIRED`: payment session expired (e.g. timeout).

#### 4. Webhook Event Payload

When configured, YallaPay sends a **POST** to the merchant’s webhook URL on status changes【7†L74-L81】. The JSON payload is【31†L119-L126】:

```json
{
  "clientReferenceId": "order_12345",
  "paymentReferenceId": "01JXF7HSW41P9FCG9YN6Z094XR",
  "status": "SUCCESSFUL",
  "timestamp": 1625247600000
}
```

| Field               | Type    | Description                                                         |
|---------------------|---------|---------------------------------------------------------------------|
| `clientReferenceId` | string  | Merchant’s reference ID (as provided in request).                  |
| `paymentReferenceId`| string  | YallaPay’s payment ID.                                             |
| `status`            | string  | `"SUCCESSFUL"`, `"FAILED"`, or `"CANCELLED"` (only these values appear in webhooks)【31†L119-L125】. |
| `timestamp`         | number  | UNIX timestamp (ms) when event was generated.                       |

**Security:** Each webhook request includes headers **`YallaPay-Signature`** and **`YallaPay-TimeStamp`**【31†L95-L103】. The signature is `HMAC-SHA-256(secretKey, rawJsonBodyBytes)`【31†L99-L103】. The client library should provide a utility to verify this signature (using the merchant’s secret webhook key from the dashboard). It must use the *raw* request body bytes exactly as received【31†L103-L107】. The timestamp header should be validated (e.g. to ensure the event is recent, preventing replay attacks)【31†L109-L111】. The library’s webhook handler example will demonstrate how to perform this check securely.

#### 5. Other Data Models

- **API Credentials:** Two tokens (test & live) are provided in the YallaPay dashboard【32†L71-L79】. These are treated like any API key; do not expose them client-side.  
- **Error Response:** YallaPay’s API likely returns JSON with `responseCode != "0"` and `responseMessage` on errors. For unknown cases (e.g. 4xx, 5xx HTTP), the client library should throw/return an error with as much detail as possible (HTTP status, body).

### Webhook Configuration

Webhooks are set in the YallaPay Dashboard (Developers → Redirects & Webhooks). Merchants must supply a **public HTTPS URL** and a **secret key**. Our libraries will not call these configuration endpoints (there are none); instead, we simply document how the merchant should verify incoming webhook calls using the secret key【31†L99-L103】. 

**Idempotency:** Webhook delivery is retried up to 24 hours on non-2xx responses【31†L138-L141】. The library should note that multiple deliveries of the same event can occur. Ensure handlers are idempotent (e.g. check if the payment is already marked paid). 

**IP Whitelisting:** For extra security, YallaPay allows whitelisting IPs that can use the API【32†L86-L95】 and, on the merchant side, recommend whitelisting YallaPay’s webhook IPs. This can be documented in a security section.

### Security Considerations

- **Transport Security:** All API calls must use HTTPS.  
- **Credentials:** Store API tokens and webhook secrets securely (e.g. in environment variables). Do not log them. Rotate/regenerate as needed【32†L71-L79】.  
- **Signature Verification:** Always verify `YallaPay-Signature` on webhooks using HMAC-SHA256【31†L99-L103】. A mismatch or missing header should result in rejecting the webhook.  
- **Replay Protection:** Check the `YallaPay-TimeStamp` header and reject events older than a safe threshold (e.g. 5 minutes)【31†L109-L111】.  
- **IP Whitelist:** Optionally allow configuration of IP restrictions on the API client side.  
- **Rate Limiting:** Throttle requests to avoid hitting any undocumented rate limits. Implement retries with exponential backoff on status 429 or transient 5xx errors.  
- **Logging:** Log requests and responses (at least metadata, not sensitive data) for debugging, especially errors.

## Client Library Design

### Common Design (JS/TS and Java)

Both libraries will encapsulate the HTTP calls and data models. Key design points: 

- **Client Class:** A main class (e.g. `YallaPayClient`) initialized with configuration:
  - `apiKey` (string) – YallaPay Bearer token.
  - `mode` (enum/test or live) – to pick correct base URL or credentials (if URLs differ; currently they do not).
  - `timeout`, `baseUrl` (string, defaults shown above), and retry/backoff settings.
  - `webhookSecret` (string, optional) – for verifying webhook signatures.

- **Methods:** At minimum:
  - `createPaymentLink(params)` – for one-time payments. Returns a promise/future of a response object containing `paymentUrl`.
  - `createSubscriptionLink(params)` – for subscriptions.
  - `getPaymentStatus(clientReferenceId, transactionDate)` – returns payment status object.
  - `verifyWebhook(payload, signature, timestamp)` – returns true/false (or throws on invalid)【31†L99-L103】. This helps the merchant validate incoming webhooks.
  
- **Data Models:** Define types or classes for request and response payloads (see models above).
  - For TS: interfaces like `PaymentLinkParams`, `SubscriptionConfig`, `PaymentStatusResponse`, etc.
  - For Java: POJOs like `CreatePaymentLinkRequest`, `SubscriptionConfiguration`, `PaymentStatusResponse`, etc.
  
- **Async Handling:**
  - **JS/TS:** Use `async/await` or Promises. All methods return a `Promise<...>`.
  - **Java:** Provide both synchronous and asynchronous versions. For example, `PaymentLinkResponse createPaymentLinkSync(...)` and `CompletableFuture<PaymentLinkResponse> createPaymentLinkAsync(...)`.
  
- **Error Handling:** 
  - Throw (JS: reject promise) a custom exception on HTTP errors or non-successful `responseCode`. 
  - Include error code/message from YallaPay if available.
  - For Java, define an exception hierarchy: e.g. `YallaPayException` (base), with subclasses `ApiException`, `SignatureException`, etc.
  
- **HTTP Client:** 
  - **JS/TS:** Use `fetch` or `axios` with retry logic.  
  - **Java:** Use a library like Apache HttpClient or Java’s built-in `HttpClient`. Support optionally injecting a `HttpClient` instance. Use OkHttp or similar for ease.
  
- **Configuration:** Allow configuring:
  - Base URL (for possible sandbox if different).
  - Timeouts, proxy settings.
  - Max retries, backoff strategy.
  - Logging hooks or adapters.

- **Documentation:** Generate docs from code (JSDoc or JavaDoc). Provide clear README with code examples.

### JavaScript/TypeScript (npm Package)

- **Package:** e.g. `@yallapay/sdk` or `yallapay-sdk`. Use semantic versioning (`MAJOR.MINOR.PATCH`).
- **Entry Point:** A class `YallaPayClient`. Example usage:

  ```ts
  import { YallaPayClient } from 'yallapay-sdk';

  const client = new YallaPayClient({ apiKey: 'sk_test_xyz', baseUrl: 'https://gateway.yallapaysudan.com' });

  // One-time payment link
  const linkResp = await client.createPaymentLink({
    amount: 1500,
    clientReferenceId: 'order123',
    description: 'Test Purchase',
    paymentSuccessfulRedirectUrl: 'https://myshop.com/success',
    paymentFailedRedirectUrl: 'https://myshop.com/fail'
  });
  console.log(linkResp.paymentUrl);
  ```

- **Types:** Provide TypeScript interfaces. For example:

  ```ts
  interface PaymentLinkParams {
    amount: number;
    clientReferenceId: string;
    description: string;
    paymentSuccessfulRedirectUrl?: string;
    paymentFailedRedirectUrl?: string;
    commissionPaidByCustomer?: boolean;
  }
  interface PaymentLinkResponse {
    responseCode: string;
    responseMessage: string;
    paymentUrl: string;
    // ...currentDate, currentTime if needed
  }
  ```

- **Async Patterns:** All I/O methods return `Promise`. Internally use `async/await`. 
  Support cancellation/timeouts via AbortController if desired.

- **Retry/Backoff:** Implement or use a library (e.g. `p-retry`) to retry on network errors or HTTP 429. Expose config for `maxRetries` and `backoffMillis`.

- **Webhook Handling:** Provide a utility function to validate webhooks:

  ```ts
  import crypto from 'crypto';
  function verifyWebhook(rawBody: Buffer, signature: string, secret: string, toleranceSec = 300): boolean {
    const expectedSig = crypto.createHmac('sha256', secret).update(rawBody).digest('hex');
    // Compare hex strings in time-safe manner...
    // Also check timestamp header and current time difference...
  }
  ```

- **Type Definitions:** Distributed with the npm package (either via `.ts` sources or `.d.ts`).

- **Tests:** Use a framework like Jest or Mocha. Mock HTTP responses for endpoints. Test edge cases, error flows, and signature verification.

- **CI/CD:** Use GitHub Actions to run tests on push. On tagging a release, automatically publish to npm (using `npm publish`). Ensure the `package.json` has proper `files` and `homepage`/`repository` fields.

### Java (Maven)

- **Package Structure:** e.g. `com.yallapaysudan.sdk`.  
- **Maven Coordinates:** e.g. `com.yallapaysudan:yallapay-sdk:1.0.0`. Use semantic versioning. 
- **Classes:**  
  - `YallaPayClient` – main entry point. Methods like `createPaymentLink()`, `createSubscriptionLink()`, `getPaymentStatus()`, with both sync and async variants.  
  - Request/response POJOs: `PaymentLinkResponse`, `SubscriptionLinkResponse`, `PaymentStatusResponse`, and nested classes like `SubscriptionConfiguration`.  
  - `WebhookEvent` – model for parsed webhook JSON.  
  - Exceptions: `YallaPayException` (base), `AuthenticationException`, `ApiException`, `WebhookException`, etc.  
  - (Optional) Builder classes for complex requests.

- **Sync vs Async:** 
  Provide synchronous methods returning the response object directly (blocking I/O). For async, use `CompletableFuture`. For example: 
  ```java
  CompletableFuture<PaymentLinkResponse> createPaymentLinkAsync(PaymentLinkRequest req);
  ```
  And for sync:
  ```java
  PaymentLinkResponse createPaymentLink(PaymentLinkRequest req) throws YallaPayException;
  ```

- **HTTP Client:** Possibly use Java 11+ `HttpClient` (or OkHttp). Handle JSON serialization (use Jackson or Gson). Respect timeouts and retries. 

- **Retry/Backoff:** Use a library like Failsafe or write custom with `ExecutorService`. Make retries configurable.

- **Webhook Verification:** Provide a method that takes raw JSON (or `byte[]`), the signature header, and secret; uses Java’s `Mac` class with HMACSHA256 to verify【31†L99-L103】.

  ```java
  public static boolean verifySignature(byte[] body, String signature, String secret) throws NoSuchAlgorithmException, InvalidKeyException {
      Mac hmac = Mac.getInstance("HmacSHA256");
      SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
      hmac.init(keySpec);
      byte[] computed = hmac.doFinal(body);
      String expected = bytesToHex(computed);
      return MessageDigest.isEqual(expected.getBytes(), signature.getBytes());
  }
  ```

- **Maven Build:** Include `maven-compiler-plugin`, `maven-javadoc-plugin`, `maven-source-plugin`. Sign artifacts (GPG) for Maven Central. Use `<distributionManagement>` for Sonatype OSSRH. 

- **Tests:** Use JUnit. Mock HTTP (e.g. Mockito or WireMock) to simulate API responses. Test exception paths and signature verification.

- **Documentation:** Generate javadoc and include usage in README. Examples similar to TS version:

  ```java
  YallaPayClient client = new YallaPayClient("sk_test_xyz");
  PaymentLinkResponse resp = client.createPaymentLink(1500, "https://myshop.com/success", "https://myshop.com/fail", "order123", "Test item");
  System.out.println(resp.getPaymentUrl());
  ```

- **CI/CD:** Use GitHub Actions for building, testing, and on release/tag, publish to Maven Central (via Sonatype: e.g. using `tycho` or `maven-release-plugin`). Use semantic-release or manual versioning.

## Flow Diagram

Below is a sequence diagram illustrating a typical Web Checkout payment flow, including link generation, redirect, webhook event, and status check. The merchant backend (using our library) calls YallaPay API to generate a link, redirects the customer, and processes the webhook for final confirmation.

```mermaid
sequenceDiagram
    participant Client
    participant YallaPayAPI
    participant Gateway
    participant MerchantWebhook

    Client->>YallaPayAPI: POST /generatePaymentLink (Bearer token, amount, URLs, reference…)
    YallaPayAPI-->>Client: 200 OK { paymentUrl, responseCode: "0", ... }
    Client->>Gateway: (redirect user browser to `paymentUrl`)
    Gateway->>YallaPayAPI: (customer completes payment)
    YallaPayAPI->>MerchantWebhook: POST /webhook (payload, headers: YallaPay-Signature, YallaPay-TimeStamp)
    note right of MerchantWebhook: Verify HMAC-SHA256 signature and timestamp【31†L99-L103】 
    MerchantWebhook-->>YallaPayAPI: 2XX (Acknowledged)
    Client->>YallaPayAPI: POST /getPaymentStatus (reference, date)
    YallaPayAPI-->>Client: 200 OK {status: "SUCCESSFUL", …}【29†L115-L122】
```

## Example Code

### JavaScript/TypeScript (Node.js)

```ts
import { YallaPayClient } from 'yallapay-sdk';

async function runExample() {
  const client = new YallaPayClient({
    apiKey: 'sk_test_abc123',
    baseUrl: 'https://gateway.yallapaysudan.com',
    // Optionally: mode: 'test' or 'live'
  });

  // 1. Generate a one-time payment link
  const linkResponse = await client.createPaymentLink({
    amount: 2000,
    clientReferenceId: 'order_001',
    description: 'Test Order #1',
    paymentSuccessfulRedirectUrl: 'https://myshop.com/success',
    paymentFailedRedirectUrl: 'https://myshop.com/failure'
  });
  console.log('Payment URL:', linkResponse.paymentUrl);

  // (2) Merchant would redirect user to linkResponse.paymentUrl in frontend

  // 3. Suppose the webhook hits our server; verify signature
  function handleWebhook(req: any, res: any) {
    const rawBody = req.body; // raw body bytes
    const sig = req.headers['yallapay-signature'];
    const ts = req.headers['yallapay-timestamp'];
    if (!client.verifyWebhook(rawBody, sig, ts, 'whsec_123')) {
      res.status(400).send('Invalid signature');
      return;
    }
    console.log('Webhook event:', req.body);
    res.sendStatus(200);
  }

  // 4. Optionally, check status manually (e.g. if webhook missed):
  const statusResponse = await client.getPaymentStatus('order_001', '2026-04-03');
  console.log('Payment status:', statusResponse.status);
}

runExample().catch(console.error);
```

### Java

```java
public class YallaPayDemo {
    public static void main(String[] args) throws Exception {
        YallaPayClient client = new YallaPayClient("sk_test_abc123");
        // 1. Create a one-time payment link
        PaymentLinkResponse resp = client.createPaymentLink(
            2000,
            "https://myshop.com/success",
            "https://myshop.com/failure",
            "order_001",
            "Test Order #1"
        );
        System.out.println("Payment URL: " + resp.getPaymentUrl());

        // (2) Redirect the user to resp.getPaymentUrl() ...

        // 3. Handle webhook in a servlet or handler:
        // Assume 'bodyBytes' is the raw request body, 'sigHeader' the YallaPay-Signature header, 'timestamp' header.
        boolean valid = YallaPayClient.verifyWebhook(bodyBytes, sigHeader, timestamp, "whsec_123");
        if (!valid) {
            System.out.println("Invalid webhook signature!");
            // respond 400
        } else {
            WebhookEvent event = client.parseWebhook(bodyBytes);
            System.out.println("Received webhook: status=" + event.getStatus());
            // acknowledge 200
        }

        // 4. Query payment status (optional)
        PaymentStatusResponse status = client.getPaymentStatus("order_001", LocalDate.now());
        System.out.println("Payment status: " + status.getStatus());
    }
}
```

## Packaging & Publishing

- **npm (JavaScript/TS):**  
  - Initialize `package.json` with name, version, repository, and main/module fields.  
  - Build with TypeScript (if TS) to `.js` and `.d.ts` files.  
  - Use semantic versioning: increment major for breaking changes, minor for new features, patch for fixes.  
  - Publish to npm Registry (`npm publish`). Use CI to automate publish on new tag.  
  - Provide a CHANGELOG.md (e.g. follow Keep a Changelog).  

- **Maven (Java):**  
  - Set `<groupId>com.yallapaysudan</groupId>`, `<artifactId>yallapay-sdk</artifactId>`.  
  - Configure `maven-release-plugin` and `maven-gpg-plugin` for signing.  
  - Deploy to Maven Central via OSSRH: include sources and javadoc JARs.  
  - CI (GitHub Actions) can run `mvn deploy` on tag.  

- **CI/CD:**  
  - Use GitHub Actions or similar to run tests on each PR/commit.  
  - On merge to main or a tagged commit, build and publish artifacts.  
  - Enforce code quality (linters, spellcheck).  

- **Changelog & Versioning:**  
  - Maintain a `CHANGELOG.md` or use git tags.  
  - Follow [Semantic Versioning](https://semver.org/).  
  - Document new features, fixes in each release.  

## Implementation Checklist

- [ ] **Documentation Extraction:** All API endpoints and schemas have been identified from YallaPay docs【28†L81-L90】【29†L68-L77】【31†L119-L126】.  
- [ ] **Data Models Defined:** Implement request/response classes and interfaces for all endpoints.  
- [ ] **Client Code:** Develop `createPaymentLink`, `createSubscriptionLink`, and `getPaymentStatus` methods with proper HTTP calls.  
- [ ] **Authentication:** Ensure Bearer token header is set correctly; support test vs. live credentials【32†L71-L79】.  
- [ ] **Webhook Handling:** Code signature verification (HMAC-SHA256) and timestamp checks【31†L99-L103】; parse webhook JSON.  
- [ ] **Error Handling:** Throw/reject on HTTP errors and non-zero `responseCode`.  
- [ ] **Retries:** Implement configurable retries/backoff (e.g. 3 attempts with exponential delay).  
- [ ] **TypeScript Typings / Java Classes:** Write TS interfaces or Java POJOs matching the schema tables above.  
- [ ] **Async Patterns:** Use Promises/async in JS; provide CompletableFutures in Java.  
- [ ] **Logging & Monitoring:** Include optional logging hooks; do not log sensitive data.  
- [ ] **Unit Tests:** Write tests for happy paths and error cases, including signature verification.  
- [ ] **CI Setup:** Configure automated builds and tests (e.g. GitHub Actions).  
- [ ] **NPM Packaging:** Configure `package.json`, `.npmignore`, `README.md`.  
- [ ] **Maven Packaging:** Setup `pom.xml`, distributionManagement, and signing.  
- [ ] **Publish:** Release npm package; push to GitHub and release on npm. Upload Java artifacts to Maven Central.  
- [ ] **Changelog:** Update changelog on each release, tag versions, follow semver. 

This specification, drawn from YallaPay’s official docs【28†L81-L90】【29†L68-L77】【31†L119-L126】, covers all known integration aspects. Unspecified details (rate limits, token format, etc.) are noted as *not documented* and defaults are suggested. The resulting client libraries will enable developers to securely and efficiently integrate YallaPay’s payment gateway into web and server applications.  

