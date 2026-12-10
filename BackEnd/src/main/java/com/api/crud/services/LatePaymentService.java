package com.api.crud.services;

import com.api.crud.models.enums.ProviderPaymentState;
import com.api.crud.DTO.PaymentAdminResponseDTO;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.PaymentReviewReason;
import com.api.crud.repositories.OrderWorkflowDao;
import com.api.crud.repositories.PaymentDao;
import com.api.crud.repositories.PaymentRefundDao;
import com.api.crud.services.PaymentOrderReader.VerifiedOrder;
import com.api.crud.services.PaymentOrderReader.VerifiedPayment;

import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class LatePaymentService {

    private final PaymentDao payments;
    private final OrderWorkflowDao workflow;
    private final DigitalOrderAccessService deliveries;
    private final ModelMapper mapper;
    private final PaymentRefundDao refunds;
    private final InventoryService inventory;

    public LatePaymentService(
            PaymentDao payments, OrderWorkflowDao workflow, DigitalOrderAccessService deliveries,
            ModelMapper mapper, PaymentRefundDao refunds, InventoryService inventory) {
        this.payments = payments;
        this.workflow = workflow;
        this.deliveries = deliveries;
        this.mapper = mapper;
        this.refunds = refunds;
        this.inventory = inventory;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PaymentAdminResponseDTO continueLateApproval(
            VerifiedOrder remote, Long paymentId, Long actorUserId, String reason) {
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new InvalidRequestException("Indica un motivo de hasta 500 caracteres");
        }

        Payment payment = payments.getById(paymentId).orElseThrow(ResourceNotFoundException::new);
        Order order = workflow.lockOrder(payment.getCheckout().getOrder().getIdOrder());
        payments.refreshPayment(payment);

        VerifiedPayment verified =
                remote.payments().stream()
                        .filter(candidate -> candidate.id().equals(payment.getProviderPaymentId()))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new BusinessConflictException(
                                                "Mercado Pago ya no informa este pago"));
        if (payment.getReviewReason() != PaymentReviewReason.LATE_APPROVAL
                || !OrderTransitions.canReopenLatePayment(order)
                || (order.getProviderPaymentId() != null
                        && !verified.id().equals(order.getProviderPaymentId()))
                || verified.state() != ProviderPaymentState.APPROVED
                || verified.refundedAmount().signum() != 0
                || payment.getRefundedAmount().signum() != 0
                || (verified.chargebackCaseIds() != null
                        && !verified.chargebackCaseIds().isEmpty())
                || (remote.unsettledRefundPaymentIds() != null
                        && remote.unsettledRefundPaymentIds()
                                .contains(payment.getProviderPaymentId()))) {
            throw new BusinessConflictException(
                    "El pago ya no cumple las condiciones para continuar la compra");
        }
        long outstandingApprovals =
                remote.payments().stream()
                        .filter(
                                candidate ->
                                        candidate.state() == ProviderPaymentState.APPROVED
                                                && candidate.refundedAmount().signum() == 0)
                        .count();
        if (outstandingApprovals != 1) {
            throw new BusinessConflictException(
                    "La orden tiene más de un pago aprobado; resuelve primero el posible duplicado");
        }
        if (!refunds.getAllByPaymentId(paymentId).isEmpty()) {
            throw new BusinessConflictException(
                    "La compra tiene un reembolso iniciado; continúa por el flujo de reembolso");
        }
        PaymentReviewReason issue = PaymentApprovalPolicy.approvalIssue(verified);
        if (issue != PaymentReviewReason.NONE) {
            throw new BusinessConflictException(
                    "Mercado Pago no confirma un pago apto para continuar la compra");
        }
        if (order.isStockDeducted()
                || order.getItemsOrder() == null
                || order.getItemsOrder().isEmpty()) {
            throw new BusinessConflictException("No se puede volver a reservar esta compra");
        }

        for (OrderItem item : order.getItemsOrder()) {
            if (item.getFulfillmentQuantity() > 0 && item.requiresDigitalDownload()
                    && !item.hasHistoricalDownloadLink()) {
                throw new BusinessConflictException(
                        "Falta el contenido digital histórico de un artículo de la compra");
            }
        }
        inventory.reserveForLatePayment(order);

        order.setStockDeducted(true);
        OrderTransitions.reopenWithVerifiedPayment(order);
        order.setProviderPaymentId(verified.id());
        payment.setAcceptedAt(verified.approvedAt());
        payment.setReviewReason(PaymentReviewReason.NONE);
        deliveries.restorePaidOrderAccess(order);

        OrderChangeAudit audit = new OrderChangeAudit();
        audit.setOrderId(order.getIdOrder());
        audit.setAction("LATE_PAYMENT_CONTINUED");
        audit.setPreviousValue("EXPIRED/REVIEW");
        audit.setNewValue("PENDING/PAID");
        audit.setActorUserId(actorUserId);
        audit.setReason(reason.trim());
        audit.setCreatedAt(LocalDateTime.now());
        workflow.saveAudit(audit);
        return mapper.map(payment, PaymentAdminResponseDTO.class);
    }
}
