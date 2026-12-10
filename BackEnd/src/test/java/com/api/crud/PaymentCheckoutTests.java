package com.api.crud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.api.crud.config.*;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.entity.Order;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.*;
import com.api.crud.services.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

class PaymentCheckoutTests {

    private PaymentDao payments;
    private OrderWorkflowDao workflow;
    private CheckoutGateway gateway;
    private CheckoutRequestFactory requestFactory;
    private MercadoPagoProperties properties;
    private PaymentCheckoutPersistence persistence;
    private PaymentService service;
    private Order order;
    private Map<Long, PaymentCheckout> saved;

    @BeforeEach
    void setUp() {
        payments = mock(PaymentDao.class);
        workflow = mock(OrderWorkflowDao.class);
        gateway = mock(CheckoutGateway.class);
        requestFactory = mock(CheckoutRequestFactory.class);
        properties = new MercadoPagoProperties();
        properties.setEnabled(true);
        properties.setCollectorId("99");
        UserModel user = new UserModel();
        user.setId(7L);
        order = new Order();
        order.setIdOrder(10L);
        order.setUserOrder(user);
        order.setOrderStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.PENDING);
        order.setStockDeducted(true);
        order.setExpiresAt(LocalDateTime.now().plusMinutes(30));
        order.setTotalOrder(new BigDecimal("150.00"));
        OrderItem item = new OrderItem(order, new ProductPhysical(), 1, new BigDecimal("150.00"));
        item.setIdOrderItem(11L);
        item.setProductName("Compra");
        order.setItemsOrder(List.of(item));
        UserDao users = mock(UserDao.class);
        OrderLookupDao orders = mock(OrderLookupDao.class);
        when(users.getUserByEmail("buyer@example.com")).thenReturn(Optional.of(user));
        when(orders.getOrderById(10L)).thenReturn(Optional.of(order));
        when(workflow.lockOrder(10L)).thenReturn(order);
        saved = new HashMap<>();
        when(payments.getCheckoutByOrderId(10L))
                .thenAnswer(call -> Optional.ofNullable(saved.get(10L)));
        when(payments.getCheckoutByReference(anyString()))
                .thenAnswer(
                        call ->
                                saved.values().stream()
                                        .filter(
                                                checkout ->
                                                        checkout.getReference()
                                                                .equals(call.getArgument(0)))
                                        .findFirst());
        doAnswer(
                        call -> {
                            saved.put(10L, call.getArgument(0));
                            return null;
                        })
                .when(payments)
                .saveCheckout(any());
        when(requestFactory.prepareOrderRequest(any(), anyList())).thenReturn("{\"type\":\"online\"}");
        when(gateway.createOrder(any()))
                .thenReturn(
                        new CheckoutGateway.CheckoutOrder(
                                "ORDTST123",
                                "https://www.mercadopago.com.ar/checkout?order_id=ORDTST123"));
        persistence =
                new PaymentCheckoutPersistence(
                        payments,
                        orders,
                        workflow,
                        users,
                        requestFactory,
                        properties,
                        new ModelMapperConfig().modelMapper());
        service = new PaymentService(
                persistence, mock(PaymentConfirmationService.class), gateway, mock(PaymentOrderReader.class),
                mock(MercadoPagoWebhookVerifier.class), payments, users,
                new ModelMapperConfig().modelMapper(), mock(ChargebackService.class), mock(LatePaymentService.class));
    }

    @Test
    void retriesReuseDurableReferenceAndReturnTheSameCheckoutOrder() {
        String reference = persistence.prepare("buyer@example.com", 10L, List.of());
        assertNotNull(saved.get(10L));
        assertNotNull(saved.get(10L).getRequestBody());
        assertEquals(new BigDecimal("150.00"), saved.get(10L).getAmount());
        var first = service.createCheckout("buyer@example.com", 10L);
        assertEquals(reference, persistence.prepare("buyer@example.com", 10L, List.of()));
        var retry = service.createCheckout("buyer@example.com", 10L);
        assertEquals(first.getCheckoutUrl(), retry.getCheckoutUrl());
        assertEquals(10L, retry.getOrderId());
        verify(gateway).createOrder(any());
        verify(payments, times(3)).refreshCheckout(saved.get(10L));
    }

    @Test
    void timeoutDoesNotLoseTheBindingNeededForLaterNotifications() {
        String reference = persistence.prepare("buyer@example.com", 10L, List.of());
        when(gateway.createOrder(any())).thenThrow(new ExternalServiceException("Timeout"));
        assertThrows(
                ExternalServiceException.class,
                () -> service.createCheckout("buyer@example.com", 10L));
        assertEquals(reference, saved.get(10L).getReference());
        assertNull(saved.get(10L).getProviderOrderId());
    }

    @Test
    void concurrentCancellationPreventsPublishingTheCheckoutUrl() {
        when(gateway.createOrder(any())).thenAnswer(call -> {
            order.setOrderStatus(OrderStatus.CANCELED);
            return new CheckoutGateway.CheckoutOrder(
                    "ORDTST123", "https://www.mercadopago.com.ar/checkout?order_id=ORDTST123");
        });

        assertThrows(
                BusinessConflictException.class,
                () -> service.createCheckout("buyer@example.com", 10L));
        assertNotNull(saved.get(10L).getRequestBody());
        assertNull(saved.get(10L).getCheckoutUrl());
        verify(gateway).createOrder(argThat(request ->
                saved.get(10L).getReference().equals(request.reference())
                        && saved.get(10L).getRequestBody().equals(request.body())));
    }

    @Test
    void disabledExpiredPaidAndForeignOrdersCannotStartCheckout() {
        properties.setEnabled(false);
        assertThrows(
                ExternalServiceException.class, () -> persistence.prepare("buyer@example.com", 10L, List.of()));
        verifyNoInteractions(gateway, requestFactory);
        properties.setEnabled(true);
        order.setExpiresAt(LocalDateTime.now().minusSeconds(1));
        assertThrows(
                BusinessConflictException.class, () -> persistence.prepare("buyer@example.com", 10L, List.of()));
        order.setExpiresAt(LocalDateTime.now().plusMinutes(10));
        order.setPaymentStatus(PaymentStatus.PAID);
        assertThrows(
                BusinessConflictException.class, () -> persistence.prepare("buyer@example.com", 10L, List.of()));
        UserModel other = new UserModel();
        other.setId(8L);
        order.setUserOrder(other);
        assertThrows(
                ResourceNotFoundException.class, () -> persistence.prepare("buyer@example.com", 10L, List.of()));
        assertTrue(saved.isEmpty());
    }

    @Test
    void rejectedPaymentReusesCheckoutWithoutExtendingReservationOrReservingMoreStock() {
        String reference = persistence.prepare("buyer@example.com", 10L, List.of());
        var first = service.createCheckout("buyer@example.com", 10L);
        PaymentCheckout checkout = saved.get(10L);
        Instant expiresAt = checkout.getExpiresAt();
        LocalDateTime orderDeadline = order.getExpiresAt();
        String body = checkout.getRequestBody();
        order.setPaymentStatus(PaymentStatus.FAILED);
        assertEquals(reference, persistence.prepare("buyer@example.com", 10L, List.of()));
        var retry = service.createCheckout("buyer@example.com", 10L);
        assertEquals(first.getProviderOrderId(), retry.getProviderOrderId());
        assertEquals(first.getCheckoutUrl(), retry.getCheckoutUrl());
        assertEquals(expiresAt, checkout.getExpiresAt());
        assertEquals(orderDeadline, order.getExpiresAt());
        assertEquals(body, checkout.getRequestBody());
        assertTrue(order.isStockDeducted());
        assertEquals(1, saved.size());
        verify(gateway).createOrder(any());
        verify(requestFactory).prepareOrderRequest(any(), anyList());
    }

    @Test
    void reopeningCheckoutAfterFailureStillRejectsExpiredCanceledPaidAndReviewStates() {
        String reference = persistence.prepare("buyer@example.com", 10L, List.of());
        service.createCheckout("buyer@example.com", 10L);
        order.setPaymentStatus(PaymentStatus.FAILED);
        LocalDateTime deadline = order.getExpiresAt();
        order.setExpiresAt(LocalDateTime.now().minusSeconds(1));
        assertThrows(
                BusinessConflictException.class,
                () -> service.createCheckout("buyer@example.com", 10L));
        order.setExpiresAt(deadline);
        for (OrderStatus status : List.of(OrderStatus.CANCELED, OrderStatus.EXPIRED)) {
            order.setOrderStatus(status);
            assertThrows(
                    BusinessConflictException.class,
                    () -> service.createCheckout("buyer@example.com", 10L));
        }
        order.setOrderStatus(OrderStatus.PENDING);
        for (PaymentStatus status :
                List.of(
                        PaymentStatus.PAID,
                        PaymentStatus.PARTIALLY_REFUNDED,
                        PaymentStatus.REFUNDED,
                        PaymentStatus.REVIEW,
                        PaymentStatus.CHARGED_BACK)) {
            order.setPaymentStatus(status);
            assertThrows(
                    BusinessConflictException.class,
                    () -> service.createCheckout("buyer@example.com", 10L));
        }
        verify(gateway).createOrder(any());
    }
}
