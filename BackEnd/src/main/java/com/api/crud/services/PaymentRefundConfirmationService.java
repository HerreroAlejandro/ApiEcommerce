package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.OrderStatus;
import com.api.crud.models.enums.PaymentRefundStatus;
import com.api.crud.models.enums.PaymentStatus;
import com.api.crud.repositories.OrderWorkflowDao;
import com.api.crud.repositories.PaymentRefundAttemptDao;
import com.api.crud.repositories.PaymentRefundDao;
import com.api.crud.services.PaymentOrderReader.VerifiedPayment;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PaymentRefundConfirmationService {

    private final PaymentRefundDao refunds;
    private final PaymentRefundAttemptDao attempts;
    private final OrderWorkflowDao workflow;
    private final DigitalOrderAccessService deliveries;
    private final OrderService orders;

    public PaymentRefundConfirmationService(
            PaymentRefundDao refunds, PaymentRefundAttemptDao attempts, OrderWorkflowDao workflow,
            DigitalOrderAccessService deliveries, OrderService orders) {
        this.refunds = refunds;
        this.attempts = attempts;
        this.workflow = workflow;
        this.deliveries = deliveries;
        this.orders = orders;
    }

    public void confirmRefundRequest(Payment payment, VerifiedPayment remote) {
        PaymentRefund refund = refunds.getByPaymentId(payment.getId()).orElse(null);
        if (refund == null) return;
        refunds.refresh(refund);
        if (refund.getPreviouslyRefundedAmount()
                        .add(refund.getAmount())
                        .compareTo(remote.refundedAmount())
                != 0) return;
        boolean newlyConfirmed = refund.getStatus() != PaymentRefundStatus.CONFIRMED;
        String before = refund.getStatus().name();
        if (newlyConfirmed) {
            refund.setStatus(PaymentRefundStatus.CONFIRMED);
            refund.setConfirmedAt(Instant.now());
            if (refund.isItemized()) {
                for (RefundItemAllocation allocation : refund.getItems()) {
                    OrderItem item =
                            payment.getCheckout().getOrder().getItemsOrder().stream()
                                    .filter(
                                            line ->
                                                    line.getIdOrderItem()
                                                            .equals(allocation.getOrderItemId()))
                                    .findFirst()
                                    .orElseThrow(
                                            () ->
                                                    new BusinessConflictException(
                                                            "Articulo historico no encontrado"));
                    item.setRefundedQuantity(item.getRefundedQuantity() + allocation.getQuantity());
                }
            }
        }
        confirmCurrentAttempt(payment, refund, remote, !newlyConfirmed);
        if (!newlyConfirmed) return;
        OrderChangeAudit audit = new OrderChangeAudit();
        audit.setOrderId(payment.getCheckout().getOrder().getIdOrder());
        audit.setAction("REFUND_CONFIRMED");
        audit.setPreviousValue(before);
        audit.setNewValue("CONFIRMED");
        audit.setReason("Reembolso verificado de Mercado Pago, solicitud " + refund.getId());
        audit.setCreatedAt(LocalDateTime.now());
        workflow.saveAudit(audit);
    }

    public boolean explainedItemRefunds(Payment payment, VerifiedPayment remote) {
        List<PaymentRefund> history = refunds.getAllByPaymentId(payment.getId());
        if (history.isEmpty()
                || history.stream()
                        .anyMatch(
                                refund ->
                                        !refund.isItemized()
                                                || refund.getStatus()
                                                        != PaymentRefundStatus.CONFIRMED))
            return false;
        return history.stream()
                        .map(PaymentRefund::getAmount)
                        .reduce(BigDecimal.ZERO, BigDecimal::add)
                        .compareTo(remote.refundedAmount())
                == 0;
    }

    private void confirmCurrentAttempt(
            Payment payment,
            PaymentRefund refund,
            VerifiedPayment remote,
            boolean auditSeparately) {
        PaymentRefundAttempt attempt = attempts.getById(refund.getCurrentAttemptId()).orElse(null);
        if (attempt == null) return;
        attempts.refresh(attempt);
        // Aggregate returned money does not prove which attempt performed the refund.
        if (attempt.getStatus() != PaymentRefundStatus.PROCESSING
                || attempt.getProviderRefundId() == null
                || remote.confirmedRefundIds() == null
                || !remote.confirmedRefundIds().contains(attempt.getProviderRefundId())
                || !attempt.getRefund().getId().equals(refund.getId())) return;
        attempt.setStatus(PaymentRefundStatus.CONFIRMED);
        attempt.setConfirmedAt(Instant.now());
        if (!auditSeparately) return;
        OrderChangeAudit confirmation = new OrderChangeAudit();
        confirmation.setOrderId(payment.getCheckout().getOrder().getIdOrder());
        confirmation.setAction("REFUND_ATTEMPT_CONFIRMED");
        confirmation.setPreviousValue("PROCESSING");
        confirmation.setNewValue("CONFIRMED");
        confirmation.setReason(
                "Intento "
                        + attempt.getId()
                        + ", reembolso "
                        + attempt.getProviderRefundId()
                        + " verificado en Mercado Pago");
        confirmation.setCreatedAt(LocalDateTime.now());
        workflow.saveAudit(confirmation);
    }

    public void applyFullRefund(Order order, VerifiedPayment remote) {
        if (order.getProviderPaymentId() != null
                && !remote.id().equals(order.getProviderPaymentId())) return;
        if (order.getProviderPaymentId() == null && order.getPaymentStatus() == PaymentStatus.PAID)
            return;
        if (order.getPaymentStatus() == PaymentStatus.REFUNDED) return;
        order.setProviderPaymentId(remote.id());
        OrderTransitions.recordFullRefund(order);
        deliveries.revokeOrder(order);
        orders.cancelRefundedOrder(order);
        for (OrderItem item : order.getItemsOrder()) {
            item.setRefundRequestedQuantity(item.getAmountOrderItem());
            item.setRefundedQuantity(item.getAmountOrderItem());
            if (order.getOrderStatus() == OrderStatus.CANCELED)
                item.setCanceledQuantity(item.getAmountOrderItem());
        }
    }
}
