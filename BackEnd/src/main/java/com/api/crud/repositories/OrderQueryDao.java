package com.api.crud.repositories;

import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.OrderChangeAudit;
import com.api.crud.models.enums.OrderStatus;
import com.api.crud.models.enums.PaymentStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;

public interface OrderQueryDao {

    Page<Order> search(
            Long userId,
            String email,
            OrderStatus status,
            PaymentStatus payment,
            LocalDateTime start,
            LocalDateTime end,
            Pageable pageable);

    Page<Order> getOperationalQueue(boolean includePaymentReview, Pageable pageable);

    Page<OrderChangeAudit> getOrderHistory(Long orderId, Pageable pageable);
}
