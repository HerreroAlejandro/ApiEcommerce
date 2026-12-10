package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.DigitalDelivery;
import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.OrderItem;
import com.api.crud.models.enums.DigitalDeliveryStatus;
import com.api.crud.repositories.DigitalDeliveryDao;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class DigitalOrderAccessService {
    private final DigitalDeliveryDao deliveries;
    private final DigitalDeliveryWorkflow workflow;
    private final ApplicationEventPublisher events;

    public DigitalOrderAccessService(
            DigitalDeliveryDao deliveries, DigitalDeliveryWorkflow workflow,
            ApplicationEventPublisher events) {
        this.deliveries = deliveries;
        this.workflow = workflow;
        this.events = events;
    }

    public void enablePaidOrder(Order order) {
        workflow.requirePaid(order);
        Set<Long> existing = new HashSet<>();
        boolean enabled = false;
        deliveries
                .getByOrderId(order.getIdOrder())
                .forEach(delivery -> existing.add(delivery.getOrderItem().getIdOrderItem()));
        for (OrderItem item : order.getItemsOrder()) {
            if (!item.requiresDigitalDownload()
                    || item.getRefundRequestedQuantity() > 0
                    || item.getFulfillmentQuantity() <= 0
                    || existing.contains(item.getIdOrderItem())) continue;
            if (!item.hasHistoricalDownloadLink()) {
                throw new BusinessConflictException(
                        "La compra digital requiere configurar su contenido historico");
            }
            DigitalDelivery delivery = new DigitalDelivery();
            delivery.setOrderItem(item);
            delivery.setSourceUrl(item.getDigitalDownloadLink());
            delivery.setStatus(DigitalDeliveryStatus.AVAILABLE);
            delivery.setEnabledAt(LocalDateTime.now());
            deliveries.save(delivery);
            enabled = true;
        }
        if (enabled && order.getUserOrder() != null) {
            events.publishEvent(new DigitalDownloadReady(
                    order.getUserOrder().getEmail(), order.getIdOrder()));
        }
    }

    record DigitalDownloadReady(String email, Long orderId) {}

    public void revokeOrder(Order order) {
        for (DigitalDelivery delivery : deliveries.getByOrderId(order.getIdOrder())) {
            delivery.setStatus(DigitalDeliveryStatus.REVOKED);
            delivery.setRevokedAt(LocalDateTime.now());
            delivery.invalidateToken();
        }
    }

    public void revokeItems(Order order, Set<Long> itemIds) {
        for (DigitalDelivery delivery : deliveries.getByOrderId(order.getIdOrder())) {
            if (!itemIds.contains(delivery.getOrderItem().getIdOrderItem())) continue;
            delivery.setStatus(DigitalDeliveryStatus.REVOKED);
            delivery.setRevokedAt(LocalDateTime.now());
            delivery.invalidateToken();
        }
    }

    public void restorePaidOrderAccess(Order order) {
        workflow.requirePaid(order);
        enablePaidOrder(order);
        for (DigitalDelivery delivery : deliveries.getByOrderId(order.getIdOrder())) {
            if (delivery.getStatus() != DigitalDeliveryStatus.REVOKED
                    || delivery.getOrderItem().getRefundRequestedQuantity() > 0
                    || delivery.getOrderItem().getFulfillmentQuantity() <= 0) continue;
            delivery.setStatus(
                    delivery.getAttemptCount() < delivery.effectiveDownloadLimit()
                            ? DigitalDeliveryStatus.AVAILABLE
                            : DigitalDeliveryStatus.USED);
            delivery.setRevokedAt(null);
            delivery.invalidateToken();
        }
    }
}
