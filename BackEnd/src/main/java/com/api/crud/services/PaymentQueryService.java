package com.api.crud.services;

import com.api.crud.DTO.PaymentAdminResponseDTO;
import com.api.crud.DTO.PaymentResponseDTO;
import com.api.crud.exceptions.ForbiddenOperationException;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.OrderLookupDao;
import com.api.crud.repositories.PaymentDao;
import com.api.crud.repositories.UserDao;
import com.api.crud.validation.InputRules;

import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class PaymentQueryService {
    private final PaymentDao payments;
    private final OrderLookupDao orders;
    private final UserDao users;
    private final ModelMapper mapper;

    public PaymentQueryService(
            PaymentDao payments, OrderLookupDao orders, UserDao users, ModelMapper mapper) {
        this.payments = payments;
        this.orders = orders;
        this.users = users;
        this.mapper = mapper;
    }

    private UserModel user(String email) {
        return users.getUserByEmail(email).orElseThrow(UnauthenticatedException::new);
    }

    private void staff(String email) {
        if (user(email).getRoleNames().stream()
                .noneMatch(role -> role.equals("ADMIN") || role.equals("SUPPORT")))
            throw new ForbiddenOperationException();
    }

    public List<PaymentResponseDTO> getMyPayments(String email, Long orderId) {
        long userId = user(email).getId();
        orders.getOrderById(orderId)
                .filter(
                        order ->
                                order.getUserOrder() != null
                                        && order.getUserOrder().getId() == userId)
                .orElseThrow(ResourceNotFoundException::new);
        return payments.getByOrderId(orderId).stream()
                .map(payment -> mapper.map(payment, PaymentResponseDTO.class))
                .toList();
    }

    public List<PaymentResponseDTO> getAdminPayments(String email, Long orderId) {
        staff(email);
        orders.getOrderById(orderId).orElseThrow(ResourceNotFoundException::new);
        return payments.getByOrderId(orderId).stream()
                .map(payment -> mapper.map(payment, PaymentResponseDTO.class))
                .toList();
    }

    public Page<PaymentAdminResponseDTO> getReviewPayments(String email, Pageable pageable) {
        staff(email);
        InputRules.page(pageable);
        return payments.getReviewPayments(pageable)
                .map(payment -> mapper.map(payment, PaymentAdminResponseDTO.class));
    }
}
