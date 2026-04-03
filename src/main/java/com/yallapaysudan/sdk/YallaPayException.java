package com.yallapaysudan.sdk;

/**
 * Base exception for YallaPay SDK errors.
 */
public class YallaPayException extends RuntimeException {

    public YallaPayException(String message) {
        super(message);
    }

    public YallaPayException(String message, Throwable cause) {
        super(message, cause);
    }
}