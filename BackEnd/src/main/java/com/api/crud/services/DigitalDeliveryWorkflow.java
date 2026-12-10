package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.ForbiddenOperationException;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.DigitalDelivery;
import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.OrderChangeAudit;
import com.api.crud.models.entity.UserModel;
import com.api.crud.models.enums.OrderStatus;
import com.api.crud.models.enums.PaymentStatus;
import com.api.crud.repositories.DigitalDeliveryDao;
import com.api.crud.repositories.OrderWorkflowDao;
import com.api.crud.repositories.UserDao;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class DigitalDeliveryWorkflow {

    private final DigitalDeliveryDao deliveries;
    private final OrderWorkflowDao orders;
    private final UserDao users;

    public DigitalDeliveryWorkflow(
            DigitalDeliveryDao deliveries, OrderWorkflowDao orders, UserDao users) {
        this.deliveries = deliveries;
        this.orders = orders;
        this.users = users;
    }

    UserModel user(String email) {
        return users.getUserByEmail(email).orElseThrow(UnauthenticatedException::new);
    }

    UserModel staff(String email) {
        UserModel actor = user(email);
        if (actor.getRoleNames().stream()
                .noneMatch(role -> role.equals("ADMIN") || role.equals("SUPPORT"))) {
            throw new ForbiddenOperationException();
        }
        return actor;
    }

    void requirePaid(Order order) {
        if ((order.getPaymentStatus() != PaymentStatus.PAID
                        && order.getPaymentStatus() != PaymentStatus.PARTIALLY_REFUNDED)
                || order.getOrderStatus() == OrderStatus.CANCELED
                || order.getOrderStatus() == OrderStatus.EXPIRED) {
            throw new BusinessConflictException("La compra no habilita la descarga");
        }
    }

    String requireReason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new InvalidRequestException("Debe indicar un motivo de hasta 500 caracteres");
        }
        return reason.trim();
    }

    LockedDelivery lockForBuyer(String email, Long id, boolean requirePaidOrder) {
        UserModel buyer = user(email);
        Order found = findOrder(id);
        requireOwner(found, buyer);
        Order order = orders.lockOrder(found.getIdOrder());
        requireOwner(order, buyer);
        if (requirePaidOrder) requirePaid(order);
        return new LockedDelivery(order, lockDelivery(id), buyer);
    }

    LockedDelivery lockForStaff(String email, Long id) {
        UserModel actor = staff(email);
        Order order = orders.lockOrder(findOrder(id).getIdOrder());
        requirePaid(order);
        return new LockedDelivery(order, lockDelivery(id), actor);
    }

    DigitalDelivery lockForRecovery(Long id) {
        orders.lockOrder(findOrder(id).getIdOrder());
        return lockDelivery(id);
    }

    private Order findOrder(Long id) {
        return deliveries.getById(id)
                .orElseThrow(ResourceNotFoundException::new)
                .getOrderItem()
                .getOrder();
    }

    private DigitalDelivery lockDelivery(Long id) {
        return deliveries.lockById(id).orElseThrow(ResourceNotFoundException::new);
    }

    private void requireOwner(Order order, UserModel buyer) {
        if (order.getUserOrder() == null || order.getUserOrder().getId() != buyer.getId()) {
            throw new ResourceNotFoundException();
        }
    }

    void audit(
            DigitalDelivery delivery,
            UserModel actor,
            String action,
            String before,
            String after,
            String reason) {
        OrderChangeAudit audit = new OrderChangeAudit();
        audit.setOrderId(delivery.getOrderItem().getOrder().getIdOrder());
        audit.setActorUserId(actor.getId());
        audit.setAction(action);
        audit.setPreviousValue(delivery.getId() + ":" + before);
        audit.setNewValue(delivery.getId() + ":" + after);
        audit.setReason(reason);
        audit.setCreatedAt(LocalDateTime.now());
        orders.saveAudit(audit);
    }

    record LockedDelivery(Order order, DigitalDelivery delivery, UserModel actor) {}
}
