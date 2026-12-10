package com.api.crud.services;

import com.api.crud.exceptions.RefundRejectedException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefundDispatcher {

    private final PaymentRefundPersistence persistence;
    private final RefundGateway gateway;
    private final PaymentOrderReader paymentOrders;

    public RefundDispatcher(
            PaymentRefundPersistence persistence, RefundGateway gateway, PaymentOrderReader paymentOrders) {
        this.persistence = persistence;
        this.gateway = gateway;
        this.paymentOrders = paymentOrders;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void dispatch(String email, String refundId) {
        RefundGateway.RefundRequest request = persistence.pendingDispatch(email, refundId);
        if (request == null) return;

        RefundGateway.RefundReceipt receipt;
        try {
            receipt = gateway.refundPayment(request);
        } catch (RefundRejectedException rejection) {
            PaymentOrderReader.VerifiedOrder remote = paymentOrders.getOrder(request.providerOrderId());
            persistence.recordRejection(
                    refundId, request.attemptId(), rejection.getProviderCode(), remote);
            return;
        }
        persistence.recordAcceptance(refundId, request.attemptId(), receipt);
    }
}
