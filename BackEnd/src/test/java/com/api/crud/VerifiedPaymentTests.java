package com.api.crud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.api.crud.models.enums.ProviderPaymentState;
import com.api.crud.services.PaymentOrderReader.VerifiedPayment;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

class VerifiedPaymentTests {

    @Test
    void rejectsAStateThatDoesNotMatchTheProviderCode() {
        assertThrows(IllegalArgumentException.class, () -> new VerifiedPayment(
                "PAY1", "order", "collector", "ARS", BigDecimal.TEN, BigDecimal.ZERO,
                "pending", "credit_card", "visa", null, Instant.EPOCH, false, Set.of(),
                null, null, Set.of(), ProviderPaymentState.APPROVED));
    }

    @Test
    void derivesTheHistoricalChargebackStateFromTheCodeAndDetail() {
        var payment = new VerifiedPayment(
                "PAY1", "order", "collector", "ARS", BigDecimal.TEN, BigDecimal.ZERO,
                "charged_back", "credit_card", "visa", Instant.EPOCH, Instant.EPOCH, false,
                Set.of(), "reimbursed", null, Set.of());

        assertEquals(ProviderPaymentState.REIMBURSED_CHARGEBACK, payment.state());
        assertEquals("charged_back", payment.status());
        assertEquals("reimbursed", payment.statusDetail());

        assertThrows(IllegalArgumentException.class, () -> new VerifiedPayment(
                "PAY1", "order", "collector", "ARS", BigDecimal.TEN, BigDecimal.ZERO,
                "charged_back", "credit_card", "visa", Instant.EPOCH, Instant.EPOCH, false,
                Set.of(), null, null, Set.of(), ProviderPaymentState.REIMBURSED_CHARGEBACK));
    }
}
