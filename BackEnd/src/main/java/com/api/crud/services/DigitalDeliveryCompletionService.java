package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.DigitalDelivery;
import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.ProductDigital;
import com.api.crud.models.entity.UserModel;
import com.api.crud.models.enums.DigitalDeliveryStatus;
import com.api.crud.repositories.DigitalDeliveryDao;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Service
public class DigitalDeliveryCompletionService {

    private final DigitalDeliveryDao deliveries;
    private final DigitalDeliveryWorkflow workflow;

    public DigitalDeliveryCompletionService(
            DigitalDeliveryDao deliveries, DigitalDeliveryWorkflow workflow) {
        this.deliveries = deliveries;
        this.workflow = workflow;
    }

    @Transactional
    public void completeDownload(String email, Long id) {
        // A payment may have changed while the file was already being sent.
        var locked = workflow.lockForBuyer(email, id, false);
        registerCompletion(locked.order(), locked.delivery(), locked.actor());
    }

    @Transactional
    public void confirmDelivery(String email, Long id, String reason) {
        String motive = workflow.requireReason(reason);
        var locked = workflow.lockForStaff(email, id);
        DigitalDelivery delivery = locked.delivery();
        if (delivery.getStatus() == DigitalDeliveryStatus.REVOKED || delivery.getAttemptedAt() == null)
            throw new BusinessConflictException("La entrega requiere un intento previo y acceso vigente");
        if (delivery.getFirstDownloadedAt() != null) return;
        workflow.audit(
                delivery, locked.actor(), "DIGITAL_DELIVERY_CONFIRMED", "UNCONFIRMED", "CONFIRMED", motive);
        registerCompletion(locked.order(), delivery, locked.actor());
    }

    private void registerCompletion(Order order, DigitalDelivery delivery, UserModel actor) {
        if (delivery.getFirstDownloadedAt() == null) {
            delivery.setFirstDownloadedAt(LocalDateTime.now());
        }
        if (!OrderTransitions.canCompleteDigitalDelivery(order)) return;

        Set<Long> downloadedItems = new HashSet<>();
        for (DigitalDelivery entry : deliveries.getByOrderId(order.getIdOrder())) {
            if (entry.getStatus() != DigitalDeliveryStatus.REVOKED
                    && entry.getFirstDownloadedAt() != null) {
                downloadedItems.add(entry.getOrderItem().getIdOrderItem());
            }
        }
        var items = order.getItemsOrder().stream()
                .filter(item -> item.getFulfillmentQuantity() > 0)
                .toList();
        if (items.isEmpty() || items.stream().anyMatch(item ->
                !(item.getProductOrderItem() instanceof ProductDigital)
                        || !downloadedItems.contains(item.getIdOrderItem()))) return;

        String previous = order.getOrderStatus().name();
        OrderTransitions.completeDigitalDelivery(order);
        workflow.audit(delivery, actor, "DIGITAL_ORDER_DELIVERED", previous, "DELIVERED",
                "Se registro la entrega de cada producto digital del pedido");
    }
}
