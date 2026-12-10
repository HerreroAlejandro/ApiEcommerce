package com.api.crud.services;

import java.math.BigDecimal;

public interface RefundGateway {

    RefundReceipt refundPayment(RefundRequest request);

    record RefundRequest(
            String providerOrderId, String paymentId, BigDecimal amount, String attemptId) {}

    record RefundReceipt(String id) {}
}
