package com.yallapaysudan.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Request model for querying payment status.
 */
public class PaymentStatusRequest {

    @JsonProperty("clientReferenceId")
    private String clientReferenceId;

    @JsonProperty("transactionDate")
    private String transactionDate; // YYYY-MM-DD

    // Constructors
    public PaymentStatusRequest() {}

    public PaymentStatusRequest(String clientReferenceId, String transactionDate) {
        this.clientReferenceId = clientReferenceId;
        this.transactionDate = transactionDate;
    }

    // Getters and Setters
    public String getClientReferenceId() {
        return clientReferenceId;
    }

    public void setClientReferenceId(String clientReferenceId) {
        this.clientReferenceId = clientReferenceId;
    }

    public String getTransactionDate() {
        return transactionDate;
    }

    public void setTransactionDate(String transactionDate) {
        this.transactionDate = transactionDate;
    }
}