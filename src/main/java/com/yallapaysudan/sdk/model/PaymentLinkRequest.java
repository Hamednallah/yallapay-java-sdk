package com.yallapaysudan.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Request model for generating a payment link.
 */
public class PaymentLinkRequest {

    @JsonProperty("amount")
    private int amount;

    @JsonProperty("paymentSuccessfulRedirectUrl")
    private String paymentSuccessfulRedirectUrl;

    @JsonProperty("paymentFailedRedirectUrl")
    private String paymentFailedRedirectUrl;

    @JsonProperty("clientReferenceId")
    private String clientReferenceId;

    @JsonProperty("description")
    private String description;

    @JsonProperty("commissionPaidByCustomer")
    private Boolean commissionPaidByCustomer;

    @JsonProperty("subscriptionConfiguration")
    private SubscriptionConfiguration subscriptionConfiguration;
    public PaymentLinkRequest() {}

    public PaymentLinkRequest(int amount, String paymentSuccessfulRedirectUrl, String paymentFailedRedirectUrl,
                              String clientReferenceId, String description) {
        this.amount = amount;
        this.paymentSuccessfulRedirectUrl = paymentSuccessfulRedirectUrl;
        this.paymentFailedRedirectUrl = paymentFailedRedirectUrl;
        this.clientReferenceId = clientReferenceId;
        this.description = description;
        this.commissionPaidByCustomer = false; // default
    }

    // Getters and Setters
    public int getAmount() {
        return amount;
    }

    public void setAmount(int amount) {
        this.amount = amount;
    }

    public String getPaymentSuccessfulRedirectUrl() {
        return paymentSuccessfulRedirectUrl;
    }

    public void setPaymentSuccessfulRedirectUrl(String paymentSuccessfulRedirectUrl) {
        this.paymentSuccessfulRedirectUrl = paymentSuccessfulRedirectUrl;
    }

    public String getPaymentFailedRedirectUrl() {
        return paymentFailedRedirectUrl;
    }

    public void setPaymentFailedRedirectUrl(String paymentFailedRedirectUrl) {
        this.paymentFailedRedirectUrl = paymentFailedRedirectUrl;
    }

    public String getClientReferenceId() {
        return clientReferenceId;
    }

    public void setClientReferenceId(String clientReferenceId) {
        this.clientReferenceId = clientReferenceId;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Boolean getCommissionPaidByCustomer() {
        return commissionPaidByCustomer;
    }

    public void setCommissionPaidByCustomer(Boolean commissionPaidByCustomer) {
        this.commissionPaidByCustomer = commissionPaidByCustomer;
    }

    public SubscriptionConfiguration getSubscriptionConfiguration() {
        if (subscriptionConfiguration == null) {
            return null;
        }
        return new SubscriptionConfiguration(
                subscriptionConfiguration.getInterval(),
                subscriptionConfiguration.getIntervalCycle(),
                subscriptionConfiguration.getTotalCycles());
    }

    public void setSubscriptionConfiguration(SubscriptionConfiguration subscriptionConfiguration) {
        if (subscriptionConfiguration == null) {
            this.subscriptionConfiguration = null;
            return;
        }
        this.subscriptionConfiguration = new SubscriptionConfiguration(
                subscriptionConfiguration.getInterval(),
                subscriptionConfiguration.getIntervalCycle(),
                subscriptionConfiguration.getTotalCycles());
    }
}