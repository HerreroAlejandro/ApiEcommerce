package com.api.crud.services;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public interface PaymentOrderReader {

    VerifiedOrder getOrder(String id);

    record VerifiedOrder(
            String id,
            String reference,
            String collectorId,
            String currency,
            BigDecimal amount,
            boolean liveMode,
            List<VerifiedPayment> payments,
            Set<String> unsettledRefundPaymentIds) {

        public VerifiedOrder(
                String id,
                String reference,
                String collectorId,
                String currency,
                BigDecimal amount,
                boolean liveMode,
                List<VerifiedPayment> payments) {
            this(id, reference, collectorId, currency, amount, liveMode, payments, Set.of());
        }
    }

    record VerifiedPayment(
            String id,
            String reference,
            String collectorId,
            String currency,
            BigDecimal amount,
            BigDecimal refundedAmount,
            String status,
            String paymentType,
            String paymentMethod,
            Instant approvedAt,
            Instant updatedAt,
            boolean liveMode,
            Set<String> confirmedRefundIds,
            String statusDetail,
            String numericPaymentId,
            Set<String> chargebackCaseIds) {

        public VerifiedPayment(
                String id,
                String reference,
                String collectorId,
                String currency,
                BigDecimal amount,
                BigDecimal refundedAmount,
                String status,
                String paymentType,
                String paymentMethod,
                Instant approvedAt,
                Instant updatedAt,
                boolean liveMode,
                Set<String> confirmedRefundIds) {
            this(
                    id,
                    reference,
                    collectorId,
                    currency,
                    amount,
                    refundedAmount,
                    status,
                    paymentType,
                    paymentMethod,
                    approvedAt,
                    updatedAt,
                    liveMode,
                    confirmedRefundIds,
                    null,
                    null,
                    Set.of());
        }

        public VerifiedPayment(
                String id,
                String reference,
                String collectorId,
                String currency,
                BigDecimal amount,
                BigDecimal refundedAmount,
                String status,
                String paymentType,
                String paymentMethod,
                Instant approvedAt,
                Instant updatedAt,
                boolean liveMode) {
            this(
                    id,
                    reference,
                    collectorId,
                    currency,
                    amount,
                    refundedAmount,
                    status,
                    paymentType,
                    paymentMethod,
                    approvedAt,
                    updatedAt,
                    liveMode,
                    Set.of());
        }
    }
}
