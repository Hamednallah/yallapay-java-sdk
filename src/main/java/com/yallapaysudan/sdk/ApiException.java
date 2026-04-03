package com.yallapaysudan.sdk;

/**
 * Exception thrown for API-related errors, such as HTTP errors or invalid responses.
 */
public class ApiException extends YallaPayException {

    private final int httpStatusCode;

    public ApiException(String message, int httpStatusCode) {
        super(message);
        this.httpStatusCode = httpStatusCode;
    }

    public ApiException(String message, Throwable cause, int httpStatusCode) {
        super(message, cause);
        this.httpStatusCode = httpStatusCode;
    }

    public int getHttpStatusCode() {
        return httpStatusCode;
    }
}