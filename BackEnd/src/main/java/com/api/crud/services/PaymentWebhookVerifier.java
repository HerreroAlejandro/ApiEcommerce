package com.api.crud.services;

public interface PaymentWebhookVerifier {

    void verify(String resourceId, String requestId, String signature);
}
