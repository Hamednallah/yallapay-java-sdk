package com.yallapaysudan.sdk;

/**
 * Exception thrown when webhook signature verification fails.
 */
public class SignatureException extends YallaPayException {

    public SignatureException(String message) {
        super(message);
    }

    public SignatureException(String message, Throwable cause) {
        super(message, cause);
    }
}