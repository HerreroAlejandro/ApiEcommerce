package com.api.crud.services;

import com.api.crud.models.enums.ProviderPaymentState;
import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.Payment;
import com.api.crud.models.entity.PaymentCheckout;
import com.api.crud.models.enums.PaymentReviewReason;

import java.util.Set;

final class PaymentRefundPolicy {
    private PaymentRefundPolicy() {}

    static void requireRefundable(Payment payment, OnlinePaymentSettings properties) {
        PaymentCheckout checkout = payment.getCheckout();
        if (!checkout.getCollectorId().equals(properties.getCollectorId())
                || !checkout.getCurrency().equals(properties.getCurrency())
                || checkout.isLiveMode() != properties.isLiveMode()
                || !checkout.getCollectorId().equals(payment.getCollectorId())
                || !checkout.getCurrency().equals(payment.getCurrency())
                || checkout.isLiveMode() != payment.isLiveMode()
                || checkout.getAmount().compareTo(payment.getAmount()) != 0) {
            throw new BusinessConflictException(
                    "El vendedor, entorno o importe del pago requiere revision");
        }
        boolean recoveredChargeback =
                payment.providerState() == ProviderPaymentState.REIMBURSED_CHARGEBACK
                        && Set.of(
                                        PaymentReviewReason.LATE_APPROVAL,
                                        PaymentReviewReason.DUPLICATE_PAYMENT,
                                        PaymentReviewReason.NONE,
                                        PaymentReviewReason.PARTIAL_REFUND)
                                .contains(payment.getReviewReason());
        if ((payment.providerState() != ProviderPaymentState.APPROVED && !recoveredChargeback)
                || payment.getRefundedAmount().compareTo(payment.getAmount()) >= 0
                || !Set.of(
                                PaymentReviewReason.NONE,
                                PaymentReviewReason.LATE_APPROVAL,
                                PaymentReviewReason.DUPLICATE_PAYMENT,
                                PaymentReviewReason.PARTIAL_REFUND)
                        .contains(payment.getReviewReason())) {
            throw new BusinessConflictException(
                    "El pago no permite solicitar esta devolucion; los contracargos se gestionan"
                            + " por separado");
        }
    }
}
