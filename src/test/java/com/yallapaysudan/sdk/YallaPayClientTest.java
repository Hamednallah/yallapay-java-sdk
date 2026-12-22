package com.yallapaysudan.sdk;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.AppenderBase;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.yallapaysudan.sdk.model.PaymentLinkRequest;
import com.yallapaysudan.sdk.model.PaymentStatusResponse;
import com.yallapaysudan.sdk.model.SubscriptionConfiguration;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Queue;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.slf4j.LoggerFactory;

class YallaPayClientTest {

    private static final String API_KEY = "sk_test_do_not_log";
    private static final String PAYMENT_URL = "https://pay.example/secret-link";
    private static final String LINK = "/generatePaymentLink";
    private static final String SUBSCRIPTION = "/generateSubscriptionPaymentLink";
    private static final String STATUS = "/getPaymentStatus";
    private static final String LINK_CREATED =
            "{\"responseCode\":\"0\",\"responseMessage\":\"OK\",\"paymentUrl\":\"" + PAYMENT_URL + "\"}";

    @RegisterExtension
    static final WireMockExtension GATEWAY = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort()).build();

    private YallaPayClient client;

    @BeforeEach
    void setUp() {
        client = new YallaPayClient(API_KEY, GATEWAY.baseUrl(), 5, TimeUnit.SECONDS);
    }

    @Test
    void apiKeyAloneIsEnoughToBuildAClient() {
        assertDoesNotThrow(() -> new YallaPayClient(API_KEY));
    }

    @Test
    void missingApiKeyFailsAtConstruction() {
        assertThrows(NullPointerException.class, () -> new YallaPayClient(null));
    }

    @Test
    void createPaymentLinkSendsTheOrderAndReturnsTheUrl() {
        GATEWAY.stubFor(post(LINK).willReturn(okJson(LINK_CREATED)));

        assertEquals(PAYMENT_URL, client.createPaymentLink(order()).getPaymentUrl());

        GATEWAY.verify(1, postRequestedFor(urlEqualTo(LINK))
                .withHeader("Authorization", equalTo("Bearer " + API_KEY))
                .withRequestBody(equalToJson(
                        "{\"amount\":1500,\"clientReferenceId\":\"order_123\"}", true, true)));
    }

    @Test
    void createPaymentLinkIsSentOnceWhenTheGatewayFails() {
        GATEWAY.stubFor(post(LINK).willReturn(aResponse().withStatus(500)));

        ApiException e = assertThrows(ApiException.class, () -> client.createPaymentLink(order()));

        assertEquals(500, e.getHttpStatusCode());
        GATEWAY.verify(1, postRequestedFor(urlEqualTo(LINK)));
    }

    @Test
    void createPaymentLinkIsSentOnceWhenTheConnectionDrops() {
        GATEWAY.stubFor(post(LINK).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        assertThrows(ApiException.class, () -> client.createPaymentLink(order()));

        GATEWAY.verify(1, postRequestedFor(urlEqualTo(LINK)));
    }

    @Test
    void createPaymentLinkIsSentOnceWhenTheGatewayAsksForAnImmediateRetry() {
        GATEWAY.stubFor(post(LINK).willReturn(aResponse().withStatus(503).withHeader("Retry-After", "0")));

        assertThrows(ApiException.class, () -> client.createPaymentLink(order()));

        GATEWAY.verify(1, postRequestedFor(urlEqualTo(LINK)));
    }

    @Test
    void paymentDataIsNotSentToARedirectTarget() {
        GATEWAY.stubFor(post(LINK).willReturn(aResponse().withStatus(307).withHeader("Location", "/elsewhere")));
        GATEWAY.stubFor(post("/elsewhere").willReturn(okJson(LINK_CREATED)));

        assertThrows(ApiException.class, () -> client.createPaymentLink(order()));

        GATEWAY.verify(0, postRequestedFor(urlEqualTo("/elsewhere")));
    }

    @Test
    void createSubscriptionLinkReturnsTheUrl() {
        GATEWAY.stubFor(post(SUBSCRIPTION).willReturn(okJson(LINK_CREATED)));

        assertEquals(PAYMENT_URL, client.createSubscriptionLink(order()).getPaymentUrl());
    }

    @Test
    void createSubscriptionLinkIsSentOnceWhenTheGatewayFails() {
        GATEWAY.stubFor(post(SUBSCRIPTION).willReturn(aResponse().withStatus(503)));
        PaymentLinkRequest request = order();
        request.setSubscriptionConfiguration(
                new SubscriptionConfiguration(SubscriptionConfiguration.Interval.MONTH, 1, 12));

        assertThrows(ApiException.class, () -> client.createSubscriptionLink(request));

        GATEWAY.verify(1, postRequestedFor(urlEqualTo(SUBSCRIPTION)));
    }

    @Test
    void asyncFailureCarriesTheApiExceptionAsItsCause() {
        GATEWAY.stubFor(post(LINK).willReturn(aResponse().withStatus(500)));

        CompletionException e = assertThrows(CompletionException.class,
                () -> client.createPaymentLinkAsync(order()).join());

        assertEquals(ApiException.class, e.getCause().getClass());
    }

    @Test
    void gatewayErrorCodeBecomesAnApiException() {
        GATEWAY.stubFor(post(LINK).willReturn(
                okJson("{\"responseCode\":\"12\",\"responseMessage\":\"Invalid amount\"}")));

        ApiException e = assertThrows(ApiException.class, () -> client.createPaymentLink(order()));

        assertTrue(e.getMessage().contains("Invalid amount"));
    }

    @Test
    void unknownResponseFieldsDoNotFailACreatedPayment() {
        GATEWAY.stubFor(post(LINK).willReturn(
                okJson(LINK_CREATED.replace("{\"responseCode\"", "{\"addedLater\":true,\"responseCode\""))));

        assertEquals(PAYMENT_URL, client.createPaymentLink(order()).getPaymentUrl());
    }

    @Test
    void paymentStatusIsRetriedUntilTheGatewayRecovers() {
        GATEWAY.stubFor(post(STATUS).inScenario("outage").whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(503)).willSetStateTo("second"));
        GATEWAY.stubFor(post(STATUS).inScenario("outage").whenScenarioStateIs("second")
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)).willSetStateTo("up"));
        GATEWAY.stubFor(post(STATUS).inScenario("outage").whenScenarioStateIs("up")
                .willReturn(okJson("{\"clientReferenceId\":\"order_123\",\"status\":\"SUCCESSFUL\",\"amount\":1500}")));

        PaymentStatusResponse status = client.getPaymentStatus("order_123", "2026-04-03");

        assertEquals("SUCCESSFUL", status.getStatus());
        GATEWAY.verify(3, postRequestedFor(urlEqualTo(STATUS)));
    }

    @Test
    void paymentStatusIsRetriedWhenTheAnswerBreaksOff() {
        GATEWAY.stubFor(post(STATUS).willReturn(aResponse().withFault(Fault.MALFORMED_RESPONSE_CHUNK)));

        ApiException e = assertThrows(ApiException.class,
                () -> client.getPaymentStatus("order_123", "2026-04-03"));

        assertEquals(0, e.getHttpStatusCode());
        GATEWAY.verify(3, postRequestedFor(urlEqualTo(STATUS)));
    }

    @Test
    void paymentStatusGivesUpAfterThreeAttemptsWhenThrottled() {
        GATEWAY.stubFor(post(STATUS).willReturn(aResponse().withStatus(429)));

        assertThrows(ApiException.class, () -> client.getPaymentStatus("order_123", "2026-04-03"));

        GATEWAY.verify(3, postRequestedFor(urlEqualTo(STATUS)));
    }

    @Test
    void paymentStatusIsNotRetriedWhenTheRequestIsRejected() {
        GATEWAY.stubFor(post(STATUS).willReturn(aResponse().withStatus(400)));

        assertThrows(ApiException.class, () -> client.getPaymentStatus("order_123", "2026-04-03"));

        GATEWAY.verify(1, postRequestedFor(urlEqualTo(STATUS)));
    }

    @Test
    void onlyGatewayFaultsCountAgainstTheCircuitBreaker() {
        GATEWAY.stubFor(post(LINK).willReturn(aResponse().withStatus(400)));
        assertThrows(ApiException.class, () -> client.createPaymentLink(order()));
        assertEquals(0, failedCalls());

        GATEWAY.stubFor(post(LINK).willReturn(aResponse().withStatus(500)));
        assertThrows(ApiException.class, () -> client.createPaymentLink(order()));
        assertEquals(1, failedCalls());
    }

    @Test
    void apiKeyAndPaymentUrlNeverReachTheLogs() {
        GATEWAY.stubFor(post(LINK).willReturn(okJson(LINK_CREATED)));
        Queue<String> logged = new ConcurrentLinkedQueue<>();
        AppenderBase<ILoggingEvent> slf4j = new AppenderBase<>() {
            @Override
            protected void append(ILoggingEvent event) {
                logged.add(event.getLoggerName() + " " + event.getFormattedMessage());
            }
        };
        Handler jul = new Handler() {
            @Override
            public void publish(LogRecord record) {
                logged.add(record.getLoggerName() + " " + record.getMessage());
            }

            @Override
            public void flush() { }

            @Override
            public void close() { }
        };
        ch.qos.logback.classic.Logger sdkLogger =
                (ch.qos.logback.classic.Logger) LoggerFactory.getLogger("com.yallapaysudan");
        java.util.logging.Logger julRoot = java.util.logging.Logger.getLogger("");
        slf4j.start();
        sdkLogger.addAppender(slf4j);
        julRoot.addHandler(jul);
        ApiException unreadable;
        try {
            client.createPaymentLink(order());
            GATEWAY.stubFor(post(LINK).willReturn(okJson(LINK_CREATED.replace("}", ",\"currentDate\":{}}"))));
            unreadable = assertThrows(ApiException.class, () -> client.createPaymentLink(order()));
        } finally {
            sdkLogger.detachAppender(slf4j);
            julRoot.removeHandler(jul);
        }

        assertFalse(logged.isEmpty(), "the call itself is still logged");
        assertFalse(String.join("\n", logged).contains(API_KEY));
        assertFalse(String.join("\n", logged).contains(PAYMENT_URL));
        assertFalse(unreadable.getCause().getMessage().contains(PAYMENT_URL));
    }

    // RFC 4231, test case 2: a signature computed outside this code base.
    private static final byte[] BODY = "what do ya want for nothing?".getBytes(StandardCharsets.UTF_8);
    private static final String SECRET = "Jefe";
    // printf '' | openssl dgst -sha256 -hmac Jefe
    private static final String EMPTY_BODY_SIGNATURE =
            "923598ca6d64af2a5dba79dcd021a8a0fe5c5f557519adaaf0ad532d4506dd30";
    private static final String SIGNATURE = "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843";

    @Test
    void webhookWithTheRightSignatureIsAccepted() {
        assertTrue(YallaPayClient.verifyWebhook(BODY, SIGNATURE, SECRET));
    }

    @Test
    void webhookSignatureIsAcceptedInUpperCaseHex() {
        assertTrue(YallaPayClient.verifyWebhook(BODY, SIGNATURE.toUpperCase(Locale.ROOT), SECRET));
    }

    private static final long NOW = 1_766_390_400_000L;

    @Test
    void webhookWithAFreshTimestampIsAccepted() {
        assertTrue(YallaPayClient.verifyWebhook(BODY, SIGNATURE, String.valueOf(NOW - 60_000), SECRET, NOW));
        assertTrue(YallaPayClient.verifyWebhook(BODY, SIGNATURE, String.valueOf(NOW / 1000 - 60), SECRET, NOW));
    }

    @Test
    void webhookOlderThanFiveMinutesIsRejected() {
        String sixMinutesAgo = String.valueOf(NOW - 360_000);

        assertThrows(SignatureException.class,
                () -> YallaPayClient.verifyWebhook(BODY, SIGNATURE, sixMinutesAgo, SECRET, NOW));
    }

    @Test
    void webhookWithoutATimestampIsRejected() {
        assertThrows(SignatureException.class, () -> YallaPayClient.verifyWebhook(BODY, SIGNATURE, null, SECRET, NOW));
        assertThrows(SignatureException.class,
                () -> YallaPayClient.verifyWebhook(BODY, SIGNATURE, "yesterday", SECRET, NOW));
    }

    @Test
    void unsetRedirectUrlsAreLeftOutOfTheRequest() {
        GATEWAY.stubFor(post(LINK).willReturn(okJson(LINK_CREATED)));
        PaymentLinkRequest request = new PaymentLinkRequest();
        request.setAmount(1500);
        request.setClientReferenceId("order_123");
        request.setDescription("Test Payment");

        client.createPaymentLink(request);

        GATEWAY.verify(postRequestedFor(urlEqualTo(LINK)).withRequestBody(
                com.github.tomakehurst.wiremock.client.WireMock.notMatching(".*(RedirectUrl|subscriptionConfiguration).*")));
    }

    @Test
    void webhookWithATamperedBodyIsRejected() {
        byte[] tampered = "what do ya want for something?".getBytes(StandardCharsets.UTF_8);

        assertThrows(SignatureException.class, () -> YallaPayClient.verifyWebhook(tampered, SIGNATURE, SECRET));
    }

    @Test
    void webhookWithoutASignatureOrBodyIsRejected() {
        assertThrows(SignatureException.class, () -> YallaPayClient.verifyWebhook(BODY, null, SECRET));
        assertThrows(SignatureException.class, () -> YallaPayClient.verifyWebhook(null, EMPTY_BODY_SIGNATURE, SECRET));
    }

    private long failedCalls() {
        return client.getMeterRegistry().get("resilience4j.circuitbreaker.calls")
                .tag("kind", "failed").timer().count();
    }

    private static PaymentLinkRequest order() {
        return new PaymentLinkRequest(1500, "https://shop.example/ok", "https://shop.example/fail",
                "order_123", "Test Payment");
    }
}
