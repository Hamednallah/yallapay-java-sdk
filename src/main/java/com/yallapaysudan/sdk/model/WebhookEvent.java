package com.yallapaysudan.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Model for webhook event payload.
 */
public class WebhookEvent {

    @JsonProperty("clientReferenceId")
    private String clientReferenceId;

    @JsonProperty("paymentReferenceId")
    private String paymentReferenceId;

    @JsonProperty("status")
    private String status; // SUCCESSFUL, FAILED, CANCELLED

    @JsonProperty("timestamp")
    private long timestamp; // UNIX timestamp in ms

    // Constructors
    public WebhookEvent() {}

    // Getters and Setters
    public String getClientReferenceId() {
        return clientReferenceId;
    }

    public void setClientReferenceId(String clientReferenceId) {
        this.clientReferenceId = clientReferenceId;
    }

    public String getPaymentReferenceId() {
        return paymentReferenceId;
    }

    public void setPaymentReferenceId(String paymentReferenceId) {
        this.paymentReferenceId = paymentReferenceId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}