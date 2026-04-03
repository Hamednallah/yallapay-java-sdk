package com.yallapaysudan.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Response model for payment status query.
 */
public class PaymentStatusResponse {

    @JsonProperty("clientReferenceId")
    private String clientReferenceId;

    @JsonProperty("paymentReferenceId")
    private String paymentReferenceId;

    @JsonProperty("status")
    private String status; // SUCCESSFUL, FAILED, CANCELLED, REVOKED, EXPIRED

    @JsonProperty("amount")
    private int amount;

    @JsonProperty("paymentDate")
    private String paymentDate; // YYYY-MM-DD

    @JsonProperty("paymentTime")
    private String paymentTime; // HH:MM:SS

    // Constructors
    public PaymentStatusResponse() {}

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

    public int getAmount() {
        return amount;
    }

    public void setAmount(int amount) {
        this.amount = amount;
    }

    public String getPaymentDate() {
        return paymentDate;
    }

    public void setPaymentDate(String paymentDate) {
        this.paymentDate = paymentDate;
    }

    public String getPaymentTime() {
        return paymentTime;
    }

    public void setPaymentTime(String paymentTime) {
        this.paymentTime = paymentTime;
    }

    public enum Status {
        SUCCESSFUL, FAILED, CANCELLED, REVOKED, EXPIRED
    }
}