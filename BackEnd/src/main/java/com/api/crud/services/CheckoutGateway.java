package com.api.crud.services;

import java.math.BigDecimal;
import java.util.List;

public interface CheckoutGateway {

    CheckoutOrder createOrder(CheckoutRequest request);

    List<String> getExcludedPaymentTypes();

    record CheckoutRequest(
            String reference,
            String body,
            String collectorId,
            String currency,
            BigDecimal amount,
            boolean liveMode) {}

    record CheckoutOrder(String id, String checkoutUrl) {}
}
