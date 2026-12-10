package com.api.crud.services;

import com.api.crud.models.entity.PaymentCheckout;

import java.util.List;

public interface CheckoutRequestFactory {

    // The exact request body is saved before the checkout is sent.
    String prepareOrderRequest(PaymentCheckout checkout, List<String> excludedPaymentTypes);
}
