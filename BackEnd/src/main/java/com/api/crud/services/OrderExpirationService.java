package com.api.crud.services;

import com.api.crud.models.entity.Order;
import com.api.crud.repositories.OrderWorkflowDao;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class OrderExpirationService {

    private final OrderWorkflowDao workflow;
    private final InventoryService inventory;

    @Value("${orders.expiration.reservation-minutes:30}")
    private long reservationMinutes = 30;

    public OrderExpirationService(OrderWorkflowDao workflow, InventoryService inventory) {
        this.workflow = workflow;
        this.inventory = inventory;
    }

    public List<Long> getExpiredOrderIds(LocalDateTime now, long afterId) {
        return workflow.getExpiredOrderIds(now, now.minusMinutes(reservationMinutes), afterId, 100);
    }

    @Transactional
    public boolean expireOrder(Long id) {
        Order order = workflow.lockOrder(id);
        return expireReservedOrder(order);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean expireReservedOrder(Order order) {
        // Payment reconciliation already holds the lock; do not refresh pending changes.
        if (!isDue(order, LocalDateTime.now())) return false;
        if (order.getExpiresAt() == null) {
            order.setExpiresAt(order.getPurchaseDateOrder().plusMinutes(reservationMinutes));
        }
        inventory.releaseReservation(order);
        OrderTransitions.expire(order);
        OrderAudit.record(
                workflow,
                order,
                null,
                "EXPIRE",
                "PENDING",
                "EXPIRED",
                "Vencimiento automatico de la reserva sin pago");
        return true;
    }

    private boolean isDue(Order order, LocalDateTime now) {
        if (!OrderTransitions.canExpire(order)) {
            return false;
        }
        LocalDateTime deadline = order.getExpiresAt();
        if (deadline == null && order.getPurchaseDateOrder() != null) {
            deadline = order.getPurchaseDateOrder().plusMinutes(reservationMinutes);
        }
        return deadline != null && !deadline.isAfter(now);
    }
}
