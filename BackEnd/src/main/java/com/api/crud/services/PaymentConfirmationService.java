package com.api.crud.services;

import com.api.crud.DTO.PaymentResponseDTO;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.*;
import com.api.crud.services.PaymentOrderReader.VerifiedOrder;
import com.api.crud.services.PaymentOrderReader.VerifiedPayment;

import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

// decide cómo un pago verificado afecta a la orden.
@Service
public class PaymentConfirmationService {

    private final PaymentDao payments;

    private final OrderWorkflowDao workflow;

    private final DigitalDeliveryService deliveries;

    private final OrderExpirationService expiration;

    private final ModelMapper mapper;

    private final PaymentRefundDao refunds;
    private final PaymentRefundConfirmationService refundConfirmation;
    private final ChargebackLifecycle chargebacks;

    public PaymentConfirmationService(
            PaymentDao payments,
            OrderWorkflowDao workflow,
            DigitalDeliveryService deliveries,
            OrderExpirationService expiration,
            ModelMapper mapper,
            PaymentRefundDao refunds,
            PaymentRefundConfirmationService refundConfirmation,
            ChargebackLifecycle chargebacks) {
        this.payments = payments;
        this.workflow = workflow;
        this.deliveries = deliveries;
        this.expiration = expiration;
        this.mapper = mapper;
        this.refunds = refunds;
        this.refundConfirmation = refundConfirmation;
        this.chargebacks = chargebacks;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<PaymentResponseDTO> applyOrder(VerifiedOrder remote) {
        PaymentCheckout initial = payments.getCheckoutByReference(remote.reference()).orElse(null);
        if (initial == null) return null;
        Order order = workflow.lockOrder(initial.getOrder().getIdOrder());
        PaymentCheckout checkout =
                payments.getCheckoutByOrderId(order.getIdOrder())
                        .orElseThrow(ResourceNotFoundException::new);
        payments.refreshCheckout(checkout);
        if (!checkout.getReference().equals(remote.reference())
                || !checkout.getCollectorId().equals(remote.collectorId())
                || !checkout.getCurrency().equals(remote.currency())
                || checkout.getAmount().compareTo(remote.amount()) != 0
                || checkout.isLiveMode() != remote.liveMode()
                || (checkout.getProviderOrderId() != null
                        && !checkout.getProviderOrderId().equals(remote.id()))) {
            throw new BusinessConflictException(
                    "La order de Mercado Pago no corresponde a este checkout");
        }
        // Also recovers the binding if creation succeeded but its HTTP response timed out.
        checkout.setProviderOrderId(remote.id());
        List<PaymentResponseDTO> result = new ArrayList<>();
        for (VerifiedPayment payment : remote.payments()) {
            result.add(applyLocked(payment, order, checkout));
        }
        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PaymentResponseDTO apply(VerifiedPayment remote) {
        if (remote.updatedAt() == null)
            throw new ExternalServiceException("El pago no tiene una version verificable");
        PaymentCheckout initial = payments.getCheckoutByReference(remote.reference()).orElse(null);
        // A seller may share this Mercado Pago account with other applications.
        if (initial == null) return null;
        Order order = workflow.lockOrder(initial.getOrder().getIdOrder());
        PaymentCheckout checkout =
                payments.getCheckoutByOrderId(order.getIdOrder())
                        .orElseThrow(ResourceNotFoundException::new);
        return applyLocked(remote, order, checkout);
    }

    private PaymentResponseDTO applyLocked(
            VerifiedPayment remote, Order order, PaymentCheckout checkout) {
        if (remote.updatedAt() == null)
            throw new ExternalServiceException("El pago no tiene una version verificable");
        if (!checkout.getReference().equals(remote.reference()))
            throw new BusinessConflictException("Referencia de pago incompatible");
        Payment payment = payments.getByProviderId(remote.id()).orElse(null);
        if (payment != null
                && !payment.getCheckout().getReference().equals(checkout.getReference()))
            throw new BusinessConflictException("El pago ya pertenece a otra compra");
        if (payment != null && remote.updatedAt().isBefore(payment.getProviderUpdatedAt()))
            return mapper.map(payment, PaymentResponseDTO.class);
        if (payment != null && remote.refundedAmount().compareTo(payment.getRefundedAmount()) < 0)
            return mapper.map(payment, PaymentResponseDTO.class);
        if (payment != null
                && payment.getAcceptedAt() == null
                && remote.id().equals(order.getProviderPaymentId())
                && Set.of(PaymentStatus.PAID, PaymentStatus.PARTIALLY_REFUNDED)
                        .contains(order.getPaymentStatus())) {
            payment.setAcceptedAt(
                    payment.getVerifiedAt() == null ? Instant.now() : payment.getVerifiedAt());
        }
        if (payment != null && remote.numericPaymentId() != null) {
            if (payment.getProviderReferenceId() != null
                    && !payment.getProviderReferenceId().equals(remote.numericPaymentId()))
                throw new BusinessConflictException("La referencia numerica del pago cambio");
            payment.setProviderReferenceId(remote.numericPaymentId());
        }
        boolean chargebackHeld =
                payment != null
                        && (payment.getReviewReason() == PaymentReviewReason.CHARGEBACK
                                || payment.getReviewReason()
                                        == PaymentReviewReason.CHARGEBACK_LOST);
        if (payment != null
                && remote.refundedAmount().signum() > 0
                && PaymentApprovalPolicy.mismatch(order, checkout, remote) == PaymentReviewReason.NONE) {
            refundConfirmation.confirmRefundRequest(payment, remote);
        }
        if (payment != null
                && (remote.updatedAt().isBefore(payment.getProviderUpdatedAt())
                        || sameSnapshot(payment, remote))) {
            if (PaymentApprovalPolicy.mismatch(order, checkout, remote) == PaymentReviewReason.NONE
                    && !chargebacks.apply(payment, remote))
                recoverReviewedPurchase(order, payment, remote);
            return mapper.map(payment, PaymentResponseDTO.class);
        }
        String previous = payment == null ? null : payment.getProviderStatus();
        boolean fresh = payment == null;
        if (payment == null) {
            payment = new Payment();
            payment.setCheckout(checkout);
            payment.setProviderPaymentId(remote.id());
        }
        payment.setProviderStatus(remote.status());
        payment.setAmount(remote.amount());
        payment.setRefundedAmount(remote.refundedAmount());
        payment.setCurrency(remote.currency());
        payment.setCollectorId(remote.collectorId());
        payment.setLiveMode(remote.liveMode());
        payment.setPaymentMethod(remote.paymentMethod());
        payment.setPaymentType(remote.paymentType());
        payment.setApprovedAt(remote.approvedAt());
        payment.setProviderUpdatedAt(remote.updatedAt());
        payment.setVerifiedAt(Instant.now());
        payment.setProviderStatusDetail(remote.statusDetail());
        if (remote.numericPaymentId() != null)
            payment.setProviderReferenceId(remote.numericPaymentId());
        PaymentReviewReason mismatch = PaymentApprovalPolicy.mismatch(order, checkout, remote);
        if (mismatch != PaymentReviewReason.NONE || !chargebackHeld)
            payment.setReviewReason(mismatch);
        if (fresh) payments.savePayment(payment);
        boolean winner = remote.id().equals(order.getProviderPaymentId());
        if (mismatch != PaymentReviewReason.NONE) {
            if (winner) hold(order);
        } else if (chargebacks.apply(payment, remote)) {
            // Chargeback lifecycle preserves fulfillment history and verifies case resolution.
        } else if ("refunded".equals(remote.status())
                && remote.refundedAmount().compareTo(remote.amount()) == 0) {
            refundConfirmation.applyFullRefund(order, remote);
        } else if ("charged_back".equals(remote.status())) {
            payment.setReviewReason(PaymentReviewReason.CHARGEBACK);
            if (winner || order.getProviderPaymentId() == null) hold(order);
        } else if (remote.refundedAmount().signum() > 0) {
            boolean explained = !chargebackHeld && refundConfirmation.explainedItemRefunds(payment, remote);
            payment.setReviewReason(
                    explained
                            ? PaymentReviewReason.NONE
                            : chargebackHeld
                                    ? PaymentReviewReason.CHARGEBACK
                                    : PaymentReviewReason.PARTIAL_REFUND);
            if (winner && explained && "approved".equals(remote.status())) {
                if (order.getPaymentStatus() == PaymentStatus.REVIEW) {
                    recoverReviewedPurchase(order, payment, remote);
                } else if (canContinue(order)
                        && PaymentApprovalPolicy.approvalIssue(remote) == PaymentReviewReason.NONE) {
                    OrderTransitions.recordVerifiedBalance(order, true);
                } else {
                    payment.setReviewReason(PaymentReviewReason.INVALID_PROVIDER_STATE);
                    hold(order);
                }
            } else if (winner || order.getProviderPaymentId() == null) {
                if (order.getProviderPaymentId() == null) order.setProviderPaymentId(remote.id());
                hold(order);
            }
        } else if ("approved".equals(remote.status())) {
            approve(order, checkout, payment, remote);
        } else if (Set.of("pending", "in_process", "authorized", "rejected", "cancelled")
                .contains(remote.status())) {
            if (winner) {
                payment.setReviewReason(PaymentReviewReason.INVALID_PROVIDER_STATE);
                hold(order);
            } else if (OrderTransitions.awaitsPayment(order)) {
                boolean pending =
                        Set.of("pending", "in_process", "authorized").contains(remote.status());
                if (pending) OrderTransitions.recordPaymentAttempt(order, true);
                else if (payments.getByOrderId(order.getIdOrder()).stream()
                        .noneMatch(
                                p ->
                                        Set.of("pending", "in_process", "authorized")
                                                .contains(p.getProviderStatus())))
                    OrderTransitions.recordPaymentAttempt(order, false);
            }
        } else {
            payment.setReviewReason(PaymentReviewReason.INVALID_PROVIDER_STATE);
            if (winner) hold(order);
        }
        OrderChangeAudit audit = new OrderChangeAudit();
        audit.setOrderId(order.getIdOrder());
        audit.setAction("PAYMENT_VERIFIED");
        audit.setPreviousValue(previous);
        audit.setNewValue(remote.status() + ":" + payment.getReviewReason());
        audit.setReason("Confirmacion verificada de Mercado Pago, pago " + remote.id());
        audit.setCreatedAt(LocalDateTime.now());
        workflow.saveAudit(audit);
        return mapper.map(payment, PaymentResponseDTO.class);
    }

    private void approve(
            Order order, PaymentCheckout checkout, Payment payment, VerifiedPayment remote) {
        if (remote.id().equals(order.getProviderPaymentId())
                && refunds.getByPaymentId(payment.getId())
                        .filter(refund -> refund.getStatus() != PaymentRefundStatus.CONFIRMED)
                        .isPresent()) return;
        boolean winner = remote.id().equals(order.getProviderPaymentId());
        if (winner && order.getPaymentStatus() == PaymentStatus.REVIEW) {
            recoverReviewedPurchase(order, payment, remote);
            return;
        }
        PaymentReviewReason issue = PaymentApprovalPolicy.approvalIssue(remote);
        if (issue != PaymentReviewReason.NONE) {
            payment.setReviewReason(issue);
            if (winner) hold(order);
            return;
        }
        if (winner && order.getPaymentStatus() == PaymentStatus.PAID) return;
        if (order.getProviderPaymentId() != null
                        && !remote.id().equals(order.getProviderPaymentId())
                || order.getPaymentStatus() == PaymentStatus.PAID) {
            payment.setReviewReason(PaymentReviewReason.DUPLICATE_PAYMENT);
            return;
        }
        if (!OrderTransitions.isUnpaidPendingOrder(order)
                || !order.isStockDeducted()
                || !remote.approvedAt().isBefore(checkout.getExpiresAt())) {
            payment.setReviewReason(PaymentReviewReason.LATE_APPROVAL);
            // Release an overdue, still-unpaid reservation before flagging the money for review.
            expiration.expireReservedOrder(order);
            if (order.getProviderPaymentId() == null) {
                order.setProviderPaymentId(remote.id());
                hold(order);
            }
            return;
        }
        order.setProviderPaymentId(remote.id());
        OrderTransitions.acceptVerifiedPayment(order);
        payment.setAcceptedAt(Instant.now());
        deliveries.enablePaidOrder(order);
    }

    private boolean canContinue(Order order) {
        return order.isStockDeducted()
                && Set.of(
                                OrderStatus.PENDING,
                                OrderStatus.CONFIRMED,
                                OrderStatus.SHIPPED,
                                OrderStatus.DELIVERED)
                        .contains(order.getOrderStatus());
    }

    // This is a verified recovery of an accepted purchase, never a second initial approval.
    private void recoverReviewedPurchase(Order order, Payment payment, VerifiedPayment remote) {
        if (order.getPaymentStatus() != PaymentStatus.REVIEW
                || !remote.id().equals(order.getProviderPaymentId())
                || !"approved".equals(remote.status())) return;
        if (refunds.getByPaymentId(payment.getId())
                        .filter(
                                refund ->
                                        !refund.isItemized()
                                                || refund.getStatus()
                                                        != PaymentRefundStatus.CONFIRMED)
                        .isPresent()
                || refunds.getAllByPaymentId(payment.getId()).stream()
                        .anyMatch(
                                refund ->
                                        !refund.isItemized()
                                                || refund.getStatus()
                                                        != PaymentRefundStatus.CONFIRMED)) return;
        if (order.getOrderStatus() == OrderStatus.CANCELED
                || order.getOrderStatus() == OrderStatus.EXPIRED) {
            payment.setReviewReason(PaymentReviewReason.LATE_APPROVAL);
            return;
        }
        if (payment.getAcceptedAt() == null || !canContinue(order)) {
            payment.setReviewReason(PaymentReviewReason.INVALID_PROVIDER_STATE);
            return;
        }
        PaymentReviewReason issue = PaymentApprovalPolicy.approvalIssue(remote);
        if (issue != PaymentReviewReason.NONE) {
            payment.setReviewReason(issue);
            return;
        }
        if (remote.refundedAmount().signum() > 0 && !refundConfirmation.explainedItemRefunds(payment, remote)) {
            payment.setReviewReason(PaymentReviewReason.PARTIAL_REFUND);
            return;
        }
        if (remote.refundedAmount().compareTo(remote.amount()) >= 0) return;
        OrderTransitions.resolvePaymentReview(order, remote.refundedAmount().signum() != 0);
        payment.setReviewReason(PaymentReviewReason.NONE);
        deliveries.restorePaidOrderAccess(order);
        OrderChangeAudit audit = new OrderChangeAudit();
        audit.setOrderId(order.getIdOrder());
        audit.setAction("PAYMENT_REVIEW_RESOLVED");
        audit.setPreviousValue("REVIEW");
        audit.setNewValue(order.getPaymentStatus().name());
        audit.setReason(
                "Compra previamente aceptada recuperada mediante verificacion de Mercado Pago, pago"
                    + " "
                        + remote.id());
        audit.setCreatedAt(LocalDateTime.now());
        workflow.saveAudit(audit);
    }

    private void hold(Order order) {
        if (order.getPaymentStatus() == PaymentStatus.REVIEW) return;
        OrderTransitions.holdPaymentForReview(order);
        deliveries.revokeOrder(order);
    }

    private boolean sameSnapshot(Payment saved, VerifiedPayment remote) {
        return saved.getProviderUpdatedAt().equals(remote.updatedAt())
                && Objects.equals(saved.getProviderStatus(), remote.status())
                && Objects.equals(saved.getProviderStatusDetail(), remote.statusDetail())
                && saved.getAmount().compareTo(remote.amount()) == 0
                && saved.getRefundedAmount().compareTo(remote.refundedAmount()) == 0
                && Objects.equals(saved.getCurrency(), remote.currency())
                && Objects.equals(saved.getCollectorId(), remote.collectorId())
                && saved.isLiveMode() == remote.liveMode()
                && Objects.equals(saved.getPaymentMethod(), remote.paymentMethod())
                && Objects.equals(saved.getPaymentType(), remote.paymentType())
                && Objects.equals(saved.getApprovedAt(), remote.approvedAt());
    }
}
