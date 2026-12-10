package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.Order;
import com.api.crud.models.enums.DeliveryMethod;
import com.api.crud.models.enums.OrderStatus;
import com.api.crud.models.enums.PaymentStatus;
import com.api.crud.models.enums.SalesChannel;

final class OrderTransitions {

    private OrderTransitions() {}

    static void initializeOnline(Order order) {
        order.setOrderStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.PENDING);
    }

    static void initializeStoreSale(Order order, boolean delivered) {
        order.setOrderStatus(delivered ? OrderStatus.DELIVERED : OrderStatus.CONFIRMED);
        order.setPaymentStatus(PaymentStatus.PAID);
    }

    static boolean awaitsPayment(Order order) {
        return order.getPaymentStatus() == PaymentStatus.PENDING
                || order.getPaymentStatus() == PaymentStatus.FAILED;
    }

    static boolean canExpire(Order order) {
        return order.getSalesChannel() == SalesChannel.ONLINE && isUnpaidPendingOrder(order);
    }

    static boolean isUnpaidPendingOrder(Order order) {
        return order.getOrderStatus() == OrderStatus.PENDING && awaitsPayment(order);
    }

    static void expire(Order order) {
        require(canExpire(order));
        order.setOrderStatus(OrderStatus.EXPIRED);
    }

    static boolean isBeforeDispatch(Order order) {
        return order.getOrderStatus() == OrderStatus.PENDING
                || order.getOrderStatus() == OrderStatus.CONFIRMED;
    }

    static boolean wasDispatchedForShipping(Order order) {
        return order.getDeliveryMethod() == DeliveryMethod.SHIPPING
                && (order.getOrderStatus() == OrderStatus.SHIPPED
                        || order.getOrderStatus() == OrderStatus.DELIVERED);
    }

    static void requireCancellation(Order order) {
        if (order.getPaymentStatus() == PaymentStatus.REVIEW) {
            throw new BusinessConflictException(
                    "No se puede cancelar una orden con el pago en revision");
        }
        if (!isBeforeDispatch(order) || hasPaidBalance(order)) {
            throw new BusinessConflictException(
                    "La cancelacion requiere una orden sin enviar y sin pago pendiente de"
                            + " reembolso");
        }
    }

    static void cancel(Order order) {
        requireCancellation(order);
        order.setOrderStatus(OrderStatus.CANCELED);
    }

    static void cancelForChargeback(Order order) {
        require(isBeforeDispatch(order));
        order.setOrderStatus(OrderStatus.CANCELED);
    }

    static boolean canReopenLatePayment(Order order) {
        return order.getOrderStatus() == OrderStatus.EXPIRED
                && order.getPaymentStatus() == PaymentStatus.REVIEW;
    }

    static void reopenWithVerifiedPayment(Order order) {
        require(canReopenLatePayment(order));
        order.setOrderStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.PAID);
    }

    static void requireFulfillmentTransition(Order order, OrderStatus next, boolean digitalOnly) {
        OrderStatus current = order.getOrderStatus();
        boolean allowed = switch (next) {
            case CONFIRMED -> current == OrderStatus.PENDING;
            case SHIPPED -> current == OrderStatus.CONFIRMED
                    && order.getDeliveryMethod() == DeliveryMethod.SHIPPING
                    && !digitalOnly;
            case DELIVERED -> current == OrderStatus.SHIPPED
                    || (current == OrderStatus.CONFIRMED
                            && (digitalOnly
                                    || order.getDeliveryMethod() == DeliveryMethod.STORE_PICKUP));
            default -> false;
        };
        require(allowed && hasPaidBalance(order));
    }

    static void advanceFulfillment(Order order, OrderStatus next, boolean digitalOnly) {
        requireFulfillmentTransition(order, next, digitalOnly);
        order.setOrderStatus(next);
    }

    static boolean canCompleteDigitalDelivery(Order order) {
        return order.getDeliveryMethod() == DeliveryMethod.DIGITAL_DOWNLOAD
                && isBeforeDispatch(order)
                && hasPaidBalance(order);
    }

    static void completeDigitalDelivery(Order order) {
        require(canCompleteDigitalDelivery(order));
        order.setOrderStatus(OrderStatus.DELIVERED);
    }

    static void recordPaymentAttempt(Order order, boolean pending) {
        require(awaitsPayment(order));
        order.setPaymentStatus(pending ? PaymentStatus.PENDING : PaymentStatus.FAILED);
    }

    static void acceptVerifiedPayment(Order order) {
        require(isUnpaidPendingOrder(order) && order.isStockDeducted());
        order.setPaymentStatus(PaymentStatus.PAID);
    }

    static void holdPaymentForReview(Order order) {
        order.setPaymentStatus(PaymentStatus.REVIEW);
    }

    static void resolvePaymentReview(Order order, boolean partiallyRefunded) {
        require(order.getPaymentStatus() == PaymentStatus.REVIEW);
        recordVerifiedBalance(order, partiallyRefunded);
    }

    // Financial reconciliation can observe a verified outcome before any intermediate notification.
    static void recordVerifiedBalance(Order order, boolean partiallyRefunded) {
        order.setPaymentStatus(
                partiallyRefunded ? PaymentStatus.PARTIALLY_REFUNDED : PaymentStatus.PAID);
    }

    static void recordFullRefund(Order order) {
        order.setPaymentStatus(PaymentStatus.REFUNDED);
    }

    static void recordLostChargeback(Order order) {
        PaymentStatus current = order.getPaymentStatus();
        require(current == PaymentStatus.REVIEW || current == PaymentStatus.CHARGED_BACK);
        order.setPaymentStatus(PaymentStatus.CHARGED_BACK);
    }

    private static boolean hasPaidBalance(Order order) {
        return order.getPaymentStatus() == PaymentStatus.PAID
                || order.getPaymentStatus() == PaymentStatus.PARTIALLY_REFUNDED;
    }

    private static void require(boolean allowed) {
        if (!allowed) throw new BusinessConflictException("Transicion de orden no permitida");
    }
}
