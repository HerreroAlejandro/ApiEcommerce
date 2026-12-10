package com.api.crud.services;

import com.api.crud.DTO.ShipmentTrackingUpdateRequestDTO;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.OrderShipmentStatusDao;
import com.api.crud.repositories.OrderWorkflowDao;
import com.api.crud.repositories.UserDao;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class OrderFulfillmentService {

    private final UserDao userDao;
    private final OrderWorkflowDao workflow;
    private final OrderShipmentStatusDao shipments;
    private final OrderShippingService shipping;
    private final OrderService orders;

    public OrderFulfillmentService(
            UserDao userDao, OrderWorkflowDao workflow, OrderShipmentStatusDao shipments,
            OrderShippingService shipping, OrderService orders) {
        this.userDao = userDao;
        this.workflow = workflow;
        this.shipments = shipments;
        this.shipping = shipping;
        this.orders = orders;
    }

    private void requireShipmentNotReturned(Order order) {
        if (OrderTransitions.wasDispatchedForShipping(order)
                && shipments.isShipmentReturned(order.getIdOrder())) {
            throw new BusinessConflictException("El envio ya fue devuelto");
        }
    }

    @Transactional
    public void updateShipment(String email, Long id, ShipmentTrackingUpdateRequestDTO request) {
        shipping.validate(request);
        UserModel actor = user(email);
        if (actor.getRoleNames().stream()
                .noneMatch(
                        role ->
                                role.equals("ADMIN")
                                        || role.equals("SUPPORT")
                                        || role.equals("SELLER"))) {
            throw new ForbiddenOperationException();
        }
        Order order = workflow.lockOrder(id);
        requireShipmentNotReturned(order);
        if (order.getDeliveryMethod() != DeliveryMethod.SHIPPING
                || (order.getPaymentStatus() != PaymentStatus.PAID
                        && order.getPaymentStatus() != PaymentStatus.PARTIALLY_REFUNDED)
                || (order.getOrderStatus() != OrderStatus.CONFIRMED
                        && order.getOrderStatus() != OrderStatus.SHIPPED)
                || order.getItemsOrder().stream()
                        .noneMatch(
                                item ->
                                        item.getProductOrderItem() instanceof ProductPhysical
                                                && item.getFulfillmentQuantity() > 0)) {
            throw new BusinessConflictException("El seguimiento requiere una orden fisica pagada, confirmada o enviada");
        }
        String motive = OrderAudit.requireReason(request.getReason());
        OrderShipmentTracking previous = order.getShipmentTracking();
        String oldCarrier = previous == null ? null : previous.getCarrier();
        String oldNumber = previous == null ? null : previous.getTrackingNumber();
        String oldUrl = previous == null ? null : previous.getTrackingUrl();
        shipping.updateTracking(order, request);
        OrderShipmentTracking next = order.getShipmentTracking();
        if (!Objects.equals(oldCarrier, next.getCarrier()))
            OrderAudit.record(workflow, order, actor, "SHIPMENT_CARRIER", oldCarrier, next.getCarrier(), motive);
        if (!Objects.equals(oldNumber, next.getTrackingNumber()))
            OrderAudit.record(workflow, order, actor, "SHIPMENT_NUMBER", oldNumber, next.getTrackingNumber(), motive);
        if (!Objects.equals(oldUrl, next.getTrackingUrl()))
            OrderAudit.record(workflow, order, actor, "SHIPMENT_URL", oldUrl, next.getTrackingUrl(), motive);
    }

    @Transactional
    public void updateOrderStatus(String email, Long id, OrderStatus status, String reason) {
        String motive = OrderAudit.requireReason(reason);
        if (status == null) throw new InvalidRequestException("Estado requerido");
        UserModel actor = user(email);
        boolean seller = actor.getRoleNames().contains("SELLER");
        if (actor.getRoleNames().stream()
                .noneMatch(
                        role ->
                                role.equals("ADMIN")
                                        || role.equals("SUPPORT")
                                        || role.equals("SELLER"))) {
            throw new ForbiddenOperationException();
        }
        if (seller
                && !actor.getRoleNames().contains("ADMIN")
                && !actor.getRoleNames().contains("SUPPORT")
                && status == OrderStatus.CANCELED) {
            throw new ForbiddenOperationException();
        }
        Order order = workflow.lockOrder(id);
        requireShipmentNotReturned(order);
        if (status == OrderStatus.CANCELED) {
            orders.cancelLockedOrder(order, actor, motive);
            return;
        }
        OrderStatus previous = order.getOrderStatus();
        if (previous == status) return;
        boolean digitalOnly =
                order.getItemsOrder().stream()
                        .filter(item -> item.getFulfillmentQuantity() > 0)
                        .allMatch(item -> item.getProductOrderItem() instanceof ProductDigital);
        OrderTransitions.requireFulfillmentTransition(order, status, digitalOnly);
        if (!digitalOnly
                && order.getDeliveryMethod() == DeliveryMethod.SHIPPING
                && (status == OrderStatus.SHIPPED || status == OrderStatus.DELIVERED)) {
            shipping.requireReadyToShip(order);
            if (status == OrderStatus.SHIPPED)
                order.getShipmentTracking().setShippedAt(LocalDateTime.now());
            if (status == OrderStatus.DELIVERED)
                order.getShipmentTracking().setDeliveredAt(LocalDateTime.now());
        }
        if (status == OrderStatus.DELIVERED
                && order.getDeliveryMethod() == DeliveryMethod.STORE_PICKUP) {
            if (order.getStoreSale() == null)
                throw new BusinessConflictException("El retiro no tiene datos de venta presencial");
            order.getStoreSale().setDeliveredAt(LocalDateTime.now());
        }
        OrderTransitions.advanceFulfillment(order, status, digitalOnly);
        OrderAudit.record(workflow, order, actor, "ORDER_STATUS", previous.name(), status.name(), motive);
    }

    private UserModel user(String email) {
        return userDao.getUserByEmail(email).orElseThrow(() -> new UnauthenticatedException());
    }
}
