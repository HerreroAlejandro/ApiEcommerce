package com.api.crud.services;

import com.api.crud.DTO.ReplacementShipmentRequest;
import com.api.crud.DTO.ReplacementShipmentResponse;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.*;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ReplacementShipmentService {
    private final ReplacementShipmentDao shipments;
    private final PhysicalReturnDao returns;
    private final OrderLookupDao orders;
    private final OrderWorkflowDao workflow;
    private final UserDao users;
    private final InventoryService inventory;

    public ReplacementShipmentService(ReplacementShipmentDao shipments, PhysicalReturnDao returns,
            OrderLookupDao orders, OrderWorkflowDao workflow, UserDao users, InventoryService inventory) {
        this.shipments = shipments;
        this.returns = returns;
        this.orders = orders;
        this.workflow = workflow;
        this.users = users;
        this.inventory = inventory;
    }

    public List<ReplacementShipmentResponse> getForCustomer(String email, Long orderId) {
        var actor = user(email);
        orders.getOrderById(orderId)
                .filter(order -> order.getUserOrder() != null && order.getUserOrder().getId() == actor.getId())
                .orElseThrow(ResourceNotFoundException::new);
        return list(orderId);
    }

    public List<ReplacementShipmentResponse> list(Long orderId) {
        return shipments.findByOrderId(orderId).stream().map(this::response).toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReplacementShipmentResponse create(String email, Long orderId, ReplacementShipmentRequest request) {
        UserModel actor = admin(email);
        Order order = workflow.lockOrder(orderId);
        List<ReplacementShipment> existing = shipments.findByOrderId(orderId);
        String reference = request.reference().toString();
        String url = request.trackingUrl() == null ? null : request.trackingUrl().trim();
        for (ReplacementShipment previous : existing) {
            if (!reference.equals(previous.getReference())) continue;
            var tracking = previous.getTracking();
            if (!previous.getItem().getIdOrderItem().equals(request.orderItemId())
                    || previous.getQuantity() != request.quantity()
                    || !tracking.getCarrier().equals(request.carrier().trim())
                    || !tracking.getTrackingNumber().equals(request.trackingNumber().trim())
                    || !Objects.equals(tracking.getTrackingUrl(), url))
                throw new BusinessConflictException("La referencia ya corresponde a otra solicitud de reemplazo");
            return response(previous);
        }
        requirePaidShipment(order);
        OrderItem item = order.getItemsOrder().stream()
                .filter(line -> line.getIdOrderItem().equals(request.orderItemId()))
                .findFirst().orElseThrow(ResourceNotFoundException::new);
        PhysicalReturn receipt = returns.getByOrderId(orderId)
                .filter(value -> value.getStatus() == PhysicalReturnStatus.RECEIVED)
                .orElseThrow(() -> new BusinessConflictException("Registrá primero la recepción de la devolución"));
        int received = receipt.getItems().stream()
                .filter(line -> line.getOrderItemId().equals(item.getIdOrderItem()))
                .mapToInt(PhysicalReturnLine::getReceivedQuantity)
                .sum();
        long replaced = existing.stream()
                .filter(shipment -> shipment.getItem().getIdOrderItem().equals(item.getIdOrderItem()))
                .filter(shipment -> shipment.getStatus() != ReplacementShipmentStatus.CANCELED)
                .mapToLong(ReplacementShipment::getQuantity).sum();
        int refundedAfterShipping = Math.max(0, item.getRefundRequestedQuantity() - item.getCanceledQuantity());
        if (request.quantity() > received - replaced - refundedAfterShipping)
            throw new BusinessConflictException("No quedan suficientes unidades recibidas para reemplazar");
        Product product = inventory.lockProduct(item.getProductOrderItem().getIdProduct());
        if (!(product instanceof ProductPhysical physical))
            throw new BusinessConflictException("El reemplazo requiere un producto físico");
        inventory.reserveLockedProduct(physical, request.quantity());
        OrderShipmentTracking tracking = new OrderShipmentTracking();
        tracking.setCarrier(request.carrier().trim());
        tracking.setTrackingNumber(request.trackingNumber().trim());
        tracking.setTrackingUrl(url);
        ReplacementShipment shipment = new ReplacementShipment();
        shipment.setReference(reference);
        shipment.setItem(item);
        shipment.setQuantity(request.quantity());
        shipment.setStatus(ReplacementShipmentStatus.PREPARING);
        shipment.setTracking(tracking);
        shipment.setCreatedAt(LocalDateTime.now());
        shipments.save(shipment);
        OrderAudit.record(workflow, order, actor, "REPLACEMENT_CREATED", null,
                shipment.getId().toString(), request.reason().trim());
        return response(shipment);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReplacementShipmentResponse changeStatus(
            String email, Long orderId, Long id, ReplacementShipmentStatus next) {
        UserModel actor = admin(email);
        Order order = workflow.lockOrder(orderId);
        ReplacementShipment shipment = shipments.findById(id)
                .filter(value -> value.getItem().getOrder().getIdOrder().equals(orderId))
                .orElseThrow(ResourceNotFoundException::new);
        ReplacementShipmentStatus before = shipment.getStatus();
        if (before == next) return response(shipment);
        if (next == ReplacementShipmentStatus.CANCELED && before == ReplacementShipmentStatus.PREPARING) {
            Product product = inventory.lockProduct(shipment.getItem().getProductOrderItem().getIdProduct());
            inventory.releaseLockedUnits((ProductPhysical) product, shipment.getQuantity());
        } else if (next == ReplacementShipmentStatus.SHIPPED && before == ReplacementShipmentStatus.PREPARING) {
            requirePaidShipment(order);
            shipment.getTracking().setShippedAt(LocalDateTime.now());
        } else if (next == ReplacementShipmentStatus.DELIVERED && before == ReplacementShipmentStatus.SHIPPED) {
            shipment.getTracking().setDeliveredAt(LocalDateTime.now());
        } else {
            throw new BusinessConflictException("Transición de reemplazo no permitida");
        }
        shipment.setStatus(next);
        OrderAudit.record(workflow, order, actor, "REPLACEMENT_STATUS", before.name(), next.name(),
                "Envío de reemplazo #" + shipment.getId());
        return response(shipment);
    }

    private void requirePaidShipment(Order order) {
        if (order.getDeliveryMethod() != DeliveryMethod.SHIPPING
                || order.getShippingAddress() == null
                || !OrderTransitions.wasDispatchedForShipping(order)
                || (order.getPaymentStatus() != PaymentStatus.PAID
                        && order.getPaymentStatus() != PaymentStatus.PARTIALLY_REFUNDED))
            throw new BusinessConflictException("El reemplazo requiere un pedido enviado con pago vigente");
    }

    private UserModel user(String email) {
        return users.getUserByEmail(email).orElseThrow(UnauthenticatedException::new);
    }

    private UserModel admin(String email) {
        UserModel actor = user(email);
        if (!actor.getRoleNames().contains("ADMIN")) throw new ForbiddenOperationException();
        return actor;
    }

    private ReplacementShipmentResponse response(ReplacementShipment shipment) {
        var tracking = shipment.getTracking();
        return new ReplacementShipmentResponse(shipment.getId(), shipment.getItem().getIdOrderItem(),
                shipment.getItem().getProductName(), shipment.getQuantity(), shipment.getStatus(),
                tracking.getCarrier(), tracking.getTrackingNumber(), tracking.getTrackingUrl(),
                tracking.getShippedAt(), tracking.getDeliveredAt());
    }
}
