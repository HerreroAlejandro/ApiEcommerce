package com.api.crud.services;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

public interface ChargebackGateway {

    VerifiedChargeback getChargeback(String caseId);

    record VerifiedChargeback(
            String id,
            Set<String> paymentIds,
            String currency,
            BigDecimal amount,
            boolean liveMode,
            Boolean coverageApplied,
            String documentationStatus,
            String reason,
            Instant updatedAt,
            Instant documentationDeadline) {}
}
