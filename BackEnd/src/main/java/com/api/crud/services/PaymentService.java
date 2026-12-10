package com.api.crud.services;

import com.api.crud.DTO.*;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.*;

import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// coordinan los endpoints y sus permisos.
@Service
public class PaymentService {

    private final PaymentCheckoutPersistence checkout;

    private final PaymentConfirmationService confirmations;

    private final CheckoutGateway checkoutGateway;

    private final PaymentOrderReader paymentOrders;

    private final PaymentWebhookVerifier verifier;

    private final PaymentDao payments;

    private final UserDao users;

    private final ModelMapper mapper;
    private final ChargebackService chargebacks;
    private final LatePaymentService latePayments;

    public PaymentService(
            PaymentCheckoutPersistence checkout,
            PaymentConfirmationService confirmations,
            CheckoutGateway checkoutGateway,
            PaymentOrderReader paymentOrders,
            PaymentWebhookVerifier verifier,
            PaymentDao payments,
            UserDao users,
            ModelMapper mapper,
            ChargebackService chargebacks,
            LatePaymentService latePayments) {
        this.checkout = checkout;
        this.confirmations = confirmations;
        this.checkoutGateway = checkoutGateway;
        this.paymentOrders = paymentOrders;
        this.verifier = verifier;
        this.payments = payments;
        this.users = users;
        this.mapper = mapper;
        this.chargebacks = chargebacks;
        this.latePayments = latePayments;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public CheckoutResponseDTO createCheckout(String email, Long orderId) {
        String reference = checkout.existingReference(email, orderId);
        if (reference == null) {
            reference = checkout.prepare(email, orderId, checkoutGateway.getExcludedPaymentTypes());
        }
        var dispatch = checkout.pendingDispatch(email, reference);
        if (dispatch.existing() != null) return dispatch.existing();
        return checkout.recordAcceptance(
                email, reference, checkoutGateway.createOrder(dispatch.request()));
    }

    public void webhook(String dataId, String requestId, String signature) {
        verifier.verify(dataId, requestId, signature);
        confirmations.applyOrder(paymentOrders.getOrder(dataId));
        chargebacks.synchronizeOrderCases(dataId);
    }

    private UserModel user(String email) {
        return users.getUserByEmail(email).orElseThrow(UnauthenticatedException::new);
    }

    public void synchronizeByOrderId(String email, Long orderId) {
        if (!user(email).getRoleNames().contains("ADMIN")) throw new ForbiddenOperationException();
        String providerOrderId = payments.getCheckoutByOrderId(orderId)
                .map(checkout -> checkout.getProviderOrderId())
                .filter(id -> !id.isBlank())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "El pedido no tiene una orden de Mercado Pago asociada"));
        synchronize(email, providerOrderId);
    }

    public List<PaymentAdminResponseDTO> synchronize(String email, String providerOrderId) {
        if (!user(email).getRoleNames().contains("ADMIN")) throw new ForbiddenOperationException();
        List<PaymentResponseDTO> result =
                confirmations.applyOrder(paymentOrders.getOrder(providerOrderId));
        if (result == null)
            throw new ResourceNotFoundException("El pago no pertenece a una orden de esta API");
        chargebacks.synchronizeOrderCases(providerOrderId);
        return payments.getByProviderOrderId(providerOrderId).stream()
                .map(payment -> mapper.map(payment, PaymentAdminResponseDTO.class))
                .toList();
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public PaymentAdminResponseDTO continueLatePayment(
            String email, Long paymentId, String reason) {
        UserModel actor = user(email);
        if (!actor.getRoleNames().contains("ADMIN")) throw new ForbiddenOperationException();
        String providerOrderId =
                payments.getProviderOrderIdByPaymentId(paymentId)
                        .orElseThrow(ResourceNotFoundException::new);
        var remote = paymentOrders.getOrder(providerOrderId);
        if (confirmations.applyOrder(remote) == null) {
            throw new ResourceNotFoundException("El pago no pertenece a una orden de esta API");
        }
        return latePayments.continueLateApproval(
                remote, paymentId, actor.getId(), reason);
    }
}
