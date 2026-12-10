package com.api.crud.services;

import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.OrderChangeAudit;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.OrderWorkflowDao;

import java.time.LocalDateTime;

final class OrderAudit {

    private OrderAudit() {}

    static String requireReason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new InvalidRequestException("Debe indicar un motivo de hasta 500 caracteres");
        }
        return reason.trim();
    }

    static void record(
            OrderWorkflowDao workflow,
            Order order,
            UserModel actor,
            String action,
            String before,
            String after,
            String reason) {
        OrderChangeAudit audit = new OrderChangeAudit();
        audit.setOrderId(order.getIdOrder());
        audit.setActorUserId(actor == null ? null : actor.getId());
        audit.setAction(action);
        audit.setPreviousValue(before);
        audit.setNewValue(after);
        audit.setReason(reason);
        audit.setCreatedAt(LocalDateTime.now());
        workflow.saveAudit(audit);
    }
}
