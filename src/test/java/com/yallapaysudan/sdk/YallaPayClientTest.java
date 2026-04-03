package com.yallapaysudan.sdk;

import okhttp3.*;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.io.IOException;

class YallaPayClientTest {

    @Test
    void testVerifyWebhook_ValidSignature() throws Exception {
        String secret = "test_secret";
        String body = "{\"test\":\"data\"}";
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);

        // Compute expected signature
        Mac hmac = Mac.getInstance("HmacSHA256");
        SecretKeySpec keySpec = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        hmac.init(keySpec);
        byte[] hash = hmac.doFinal(bodyBytes);
        String expectedSig = bytesToHex(hash);

        // Should not throw
        assertDoesNotThrow(() -> {
            YallaPayClient.verifyWebhook(bodyBytes, expectedSig, secret);
        });
    }

    @Test
    void testVerifyWebhook_InvalidSignature() {
        String secret = "test_secret";
        String body = "{\"test\":\"data\"}";
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);

        assertThrows(SignatureException.class, () -> {
            YallaPayClient.verifyWebhook(bodyBytes, "invalid_sig", secret);
        });
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}