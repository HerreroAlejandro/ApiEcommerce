package com.api.crud.services;

import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.PaymentCheckout;
import com.api.crud.models.enums.PaymentReviewReason;
import com.api.crud.services.PaymentOrderReader.VerifiedPayment;

import java.time.Instant;
import java.util.Set;

final class PaymentApprovalPolicy {

    private static final Set<String> ALLOWED_METHODS =
            Set.of("credit_card", "debit_card", "account_money");

    private PaymentApprovalPolicy() {}

    static PaymentReviewReason mismatch(
            Order order, PaymentCheckout checkout, VerifiedPayment payment) {
        if (order.getTotalOrder() == null
                || checkout.getAmount().compareTo(order.getTotalOrder()) != 0)
            return PaymentReviewReason.AMOUNT_MISMATCH;
        if (!checkout.getCollectorId().equals(payment.collectorId()))
            return PaymentReviewReason.COLLECTOR_MISMATCH;
        if (checkout.isLiveMode() != payment.liveMode()) return PaymentReviewReason.MODE_MISMATCH;
        if (!checkout.getCurrency().equals(payment.currency()))
            return PaymentReviewReason.CURRENCY_MISMATCH;
        if (checkout.getAmount().compareTo(payment.amount()) != 0)
            return PaymentReviewReason.AMOUNT_MISMATCH;
        if (payment.refundedAmount().compareTo(payment.amount()) > 0)
            return PaymentReviewReason.INVALID_PROVIDER_STATE;
        return PaymentReviewReason.NONE;
    }

    static PaymentReviewReason approvalIssue(VerifiedPayment remote) {
        if (!ALLOWED_METHODS.contains(remote.paymentType() == null ? "" : remote.paymentType()))
            return PaymentReviewReason.UNSUPPORTED_METHOD;
        if (remote.approvedAt() == null
                || remote.approvedAt().isAfter(Instant.now().plusSeconds(60)))
            return PaymentReviewReason.INVALID_PROVIDER_STATE;
        return PaymentReviewReason.NONE;
    }
}
