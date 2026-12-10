package com.api.crud.services;

import com.api.crud.DTO.PaymentRefundAttemptResponseDTO;
import com.api.crud.DTO.PaymentRefundResponseDTO;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.models.entity.PaymentRefund;
import com.api.crud.repositories.PaymentDao;
import com.api.crud.repositories.PaymentRefundAttemptDao;
import com.api.crud.repositories.PaymentRefundDao;
import com.api.crud.validation.InputRules;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class PaymentRefundQueryService {
    private final PaymentDao payments;
    private final PaymentRefundDao refunds;
    private final RefundAdminAccess access;
    private final ModelMapper mapper;
    private final PaymentRefundAttemptDao attempts;

    public PaymentRefundQueryService(
            PaymentDao payments, PaymentRefundDao refunds, RefundAdminAccess access,
            ModelMapper mapper, PaymentRefundAttemptDao attempts) {
        this.payments = payments;
        this.refunds = refunds;
        this.access = access;
        this.mapper = mapper;
        this.attempts = attempts;
    }

    public PaymentRefundResponseDTO getRefund(String email, Long paymentId) {
        access.requireAdmin(email);
        PaymentRefund refund =
                refunds.getByPaymentId(paymentId).orElseThrow(ResourceNotFoundException::new);
        return mapper.map(refund, PaymentRefundResponseDTO.class);
    }

    public List<PaymentRefundResponseDTO> getRefundHistory(String email, Long paymentId) {
        access.requireAdmin(email);
        payments.getById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Pago no encontrado"));
        return refunds.getAllByPaymentId(paymentId).stream()
                .map(refund -> mapper.map(refund, PaymentRefundResponseDTO.class))
                .toList();
    }

    public PaymentRefundResponseDTO getRefundById(String email, Long paymentId, String refundId) {
        access.requireAdmin(email);
        PaymentRefund refund =
                refunds.getById(refundId).orElseThrow(ResourceNotFoundException::new);
        if (!refund.getPayment().getId().equals(paymentId)) throw new ResourceNotFoundException();
        return mapper.map(refund, PaymentRefundResponseDTO.class);
    }

    public Page<PaymentRefundAttemptResponseDTO> getAttempts(
            String email, Long paymentId, Pageable pageable) {
        access.requireAdmin(email);
        InputRules.page(pageable);
        PaymentRefund refund =
                refunds.getByPaymentId(paymentId).orElseThrow(ResourceNotFoundException::new);
        return attempts.getByRefundId(refund.getId(), pageable)
                .map(attempt -> mapper.map(attempt, PaymentRefundAttemptResponseDTO.class));
    }

    public Page<PaymentRefundAttemptResponseDTO> getAttemptsForRefund(
            String email, Long paymentId, String refundId, Pageable pageable) {
        getRefundById(email, paymentId, refundId);
        InputRules.page(pageable);
        return attempts.getByRefundId(refundId, pageable)
                .map(attempt -> mapper.map(attempt, PaymentRefundAttemptResponseDTO.class));
    }
}
