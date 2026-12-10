package com.api.crud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.api.crud.DTO.ItemRefundLineRequestDTO;
import com.api.crud.DTO.ItemRefundRequestDTO;
import com.api.crud.DTO.PaymentRefundResponseDTO;
import com.api.crud.config.*;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.entity.Order;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.*;
import com.api.crud.services.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

class PaymentRefundTests {

    private PaymentDao payments;
    private PaymentRefundDao refunds;
    private PaymentRefundAttemptDao attempts;
    private Map<String, PaymentRefundAttempt> attemptRecords;
    private OrderWorkflowDao workflow;
    private ProductLockDao productLocks;
    private DigitalOrderAccessService deliveries;
    private PhysicalReturnService physicalReturns;
    private MercadoPagoClient client;
    private RefundDispatcher dispatcher;
    private PaymentRefundPersistence persistence;
    private PaymentRefundQueryService queries;
    private MercadoPagoProperties properties;
    private UserModel admin;
    private Order order;
    private Payment payment;
    private Map<String, PaymentRefund> saved;

    private PaymentOrderReader.VerifiedOrder unchangedProviderOrder(Set<String> unsettled) {
        var snapshot =
                new PaymentOrderReader.VerifiedPayment(
                        "PAY123",
                        "checkout",
                        "99",
                        "ARS",
                        new BigDecimal("100.00"),
                        BigDecimal.ZERO,
                        "approved",
                        "credit_card",
                        "visa",
                        Instant.now().minusSeconds(10),
                        Instant.now(),
                        false);
        return new PaymentOrderReader.VerifiedOrder(
                "ORDTST123",
                "checkout",
                "99",
                "ARS",
                new BigDecimal("100.00"),
                false,
                List.of(snapshot),
                unsettled);
    }

    @BeforeEach
    void setUp() {
        payments = mock(PaymentDao.class);
        refunds = mock(PaymentRefundDao.class);
        attempts = mock(PaymentRefundAttemptDao.class);
        attemptRecords = new HashMap<>();
        when(attempts.getById(anyString()))
                .thenAnswer(call -> Optional.ofNullable(attemptRecords.get(call.getArgument(0))));
        doAnswer(
                        call -> {
                            PaymentRefundAttempt attempt = call.getArgument(0);
                            attemptRecords.put(attempt.getId(), attempt);
                            return null;
                        })
                .when(attempts)
                .save(any());
        when(attempts.getByRefundId(anyString(), any()))
                .thenAnswer(
                        call ->
                                new PageImpl<>(
                                        attemptRecords.values().stream()
                                                .filter(
                                                        attempt ->
                                                                attempt.getRefund()
                                                                        .getId()
                                                                        .equals(
                                                                                call.getArgument(
                                                                                        0)))
                                                .sorted(
                                                        Comparator.comparingInt(
                                                                        PaymentRefundAttempt
                                                                                ::getAttemptNumber)
                                                                .reversed())
                                                .toList()));
        workflow = mock(OrderWorkflowDao.class);
        productLocks = mock(ProductLockDao.class);
        deliveries = mock(DigitalOrderAccessService.class);
        client = mock(MercadoPagoClient.class);
        properties = new MercadoPagoProperties();
        properties.setEnabled(true);
        properties.setCollectorId("99");
        UserDao users = mock(UserDao.class);
        admin = new UserModel();
        admin.setId(7L);
        admin.setRoles(new HashSet<>(Set.of(new Role("ADMIN"))));
        when(users.getUserByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        order = new Order();
        order.setIdOrder(10L);
        order.setOrderStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.PAID);
        order.setStockDeducted(true);
        order.setProviderPaymentId("PAY123");
        PaymentCheckout checkout = new PaymentCheckout();
        checkout.setReference("checkout");
        checkout.setOrder(order);
        checkout.setAmount(new BigDecimal("100.00"));
        checkout.setCollectorId("99");
        checkout.setCurrency("ARS");
        checkout.setProviderOrderId("ORDTST123");
        payment = new Payment();
        payment.setId(5L);
        payment.setCheckout(checkout);
        payment.setProviderPaymentId("PAY123");
        payment.setProviderStatus("approved");
        payment.setAmount(new BigDecimal("100.00"));
        payment.setRefundedAmount(new BigDecimal("0.00"));
        payment.setCurrency("ARS");
        payment.setCollectorId("99");
        payment.setReviewReason(PaymentReviewReason.NONE);
        when(payments.getById(5L)).thenReturn(Optional.of(payment));
        when(workflow.lockOrder(10L)).thenReturn(order);
        saved = new HashMap<>();
        when(refunds.getByPaymentId(5L))
                .thenAnswer(
                        call ->
                                saved.values().stream()
                                        .max(Comparator.comparing(PaymentRefund::getRequestedAt)));
        when(refunds.getById(anyString()))
                .thenAnswer(call -> Optional.ofNullable(saved.get(call.getArgument(0))));
        doAnswer(
                        call -> {
                            PaymentRefund refund = call.getArgument(0);
                            saved.put(refund.getId(), refund);
                            return null;
                        })
                .when(refunds)
                .save(any());
        when(client.refundPayment(any())).thenReturn(new RefundGateway.RefundReceipt("REF123"));
        physicalReturns = mock(PhysicalReturnService.class);
        var access = new RefundAdminAccess(users);
        queries = new PaymentRefundQueryService(payments, refunds, access,
                new ModelMapperConfig().modelMapper(), attempts);
        persistence =
                new PaymentRefundPersistence(
                        payments,
                        refunds,
                        workflow,
                        access,
                        properties,
                        deliveries,
                        physicalReturns,
                        attempts,
                        new InventoryService(productLocks));
        dispatcher = new RefundDispatcher(persistence, client, client);
    }

    @Test
    void requestIsDurableAndRetryKeepsItsKeyAmountActorAndReason() {
        String id = persistence.prepare("admin@example.com", 5L, " Devolucion acordada ");
        assertEquals(id, persistence.prepare("admin@example.com", 5L, "Otro motivo"));
        var refund = saved.get(id);
        assertEquals(7L, refund.getActorUserId());
        assertEquals("Devolucion acordada", refund.getReason());
        assertEquals(new BigDecimal("100.00"), refund.getAmount());
        assertEquals(PaymentRefundStatus.REQUESTED, refund.getStatus());
        assertEquals(PaymentStatus.REVIEW, order.getPaymentStatus());
        assertTrue(order.isStockDeducted());
        verify(deliveries).revokeOrder(order);
        verifyNoInteractions(client);
        dispatcher.dispatch("admin@example.com", id);
        dispatcher.dispatch("admin@example.com", id);
        assertEquals(PaymentRefundStatus.PROCESSING, refund.getStatus());
        assertEquals("REF123", refund.getProviderRefundId());
        verify(client).refundPayment(requestFor(refund));
        assertEquals(id, queries.getRefund("admin@example.com", 5L).getId());
        assertEquals(5L, queries.getRefund("admin@example.com", 5L).getPaymentId());
    }

    @Test
    void verifiedProviderRejectionIsRecordedWithoutReleasingFulfillmentOrSendingAgain() {
        String id = persistence.prepare("admin@example.com", 5L, "Cancelar la compra");
        when(client.refundPayment(any()))
                .thenThrow(new RefundRejectedException("cannot_refund_order", "Mercado Pago no permite reembolsar la orden en su estado actual"));
        when(client.getOrder("ORDTST123")).thenReturn(unchangedProviderOrder(Set.of()));
        dispatcher.dispatch("admin@example.com", id);
        var result = queries.getRefund("admin@example.com", 5L);
        assertEquals(PaymentRefundStatus.REJECTED, result.getStatus());
        assertEquals("cannot_refund_order", result.getRejectionCode());
        assertNotNull(result.getRejectedAt());
        assertTrue(result.getRejectionReason().contains("estado actual"));
        assertEquals(PaymentStatus.REVIEW, order.getPaymentStatus());
        assertTrue(order.isStockDeducted());
        assertEquals(id, persistence.prepare("admin@example.com", 5L, "Otro intento"));
        dispatcher.dispatch("admin@example.com", id);
        verify(client).refundPayment(any());
        verify(client).getOrder("ORDTST123");
        verify(deliveries).revokeOrder(order);
        verify(productLocks, never()).lockProduct(anyLong());
        verify(workflow)
                .saveAudit(
                        argThat(
                                audit ->
                                        "REFUND_REJECTED".equals(audit.getAction())
                                                && audit.getReason()
                                                        .contains("cannot_refund_order")));
    }

    @Test
    void manualRetryCreatesOneSuccessorAndKeepsRejectedAttemptHistoryAndOriginalIntent() {
        String id = persistence.prepare("admin@example.com", 5L, "Cancelar compra");
        when(client.refundPayment(any()))
                .thenThrow(new RefundRejectedException("cannot_refund_order", "Mercado Pago no permite reembolsar la orden en su estado actual"));
        when(client.getOrder("ORDTST123")).thenReturn(unchangedProviderOrder(Set.of()));
        dispatcher.dispatch("admin@example.com", id);
        PaymentRefundAttempt first = attemptRecords.get(id);
        assertEquals(PaymentRefundStatus.REJECTED, first.getStatus());
        admin.setId(8L);
        prepareRetry("admin@example.com", 5L, id, "Causa corregida, reintento manual");
        String successor = saved.get(id).getCurrentAttemptId();
        assertNotEquals(id, successor);
        assertEquals(2, saved.get(id).getAttemptNumber());
        assertEquals(id, attemptRecords.get(successor).getPreviousAttemptId());
        assertEquals(
                "Causa corregida, reintento manual", attemptRecords.get(successor).getReason());
        assertEquals("Cancelar compra", saved.get(id).getReason());
        assertEquals(7L, saved.get(id).getActorUserId());
        assertEquals(7L, first.getActorUserId());
        assertEquals(8L, attemptRecords.get(successor).getActorUserId());
        assertEquals(PaymentRefundStatus.REJECTED, first.getStatus());
        assertNotNull(first.getRejectedAt());
        assertNull(saved.get(id).getRejectedAt());
        assertEquals(PaymentStatus.REVIEW, order.getPaymentStatus());
        assertEquals(id, prepareRetry("admin@example.com", 5L, id, "Reenvio HTTP"));
        assertEquals(2, attemptRecords.size());
        doReturn(new RefundGateway.RefundReceipt("REF456")).when(client).refundPayment(any());
        dispatcher.dispatch("admin@example.com", id);
        dispatcher.dispatch("admin@example.com", id);
        assertEquals(PaymentRefundStatus.PROCESSING, attemptRecords.get(successor).getStatus());
        assertEquals("REF456", attemptRecords.get(successor).getProviderRefundId());
        assertEquals(PaymentRefundStatus.REJECTED, first.getStatus());
        var history = queries.getAttempts("admin@example.com", 5L, PageRequest.of(0, 20));
        assertEquals(2, history.getTotalElements());
        assertEquals(successor, history.getContent().get(0).getId());
        assertEquals("cannot_refund_order", history.getContent().get(1).getRejectionCode());
        verify(client, times(2)).refundPayment(any());
        verify(workflow)
                .saveAudit(argThat(audit -> "REFUND_RETRY_REQUESTED".equals(audit.getAction())));
    }

    @Test
    void uncertainProcessingAndConfirmedRequestsCannotCreateANewKey() {
        String id = persistence.prepare("admin@example.com", 5L, "Cancelar");
        for (PaymentRefundStatus state :
                List.of(
                        PaymentRefundStatus.REQUESTED,
                        PaymentRefundStatus.PROCESSING,
                        PaymentRefundStatus.CONFIRMED)) {
            saved.get(id).setStatus(state);
            attemptRecords.get(id).setStatus(state);
            assertThrows(
                    BusinessConflictException.class,
                    () -> persistence.prepareRetry("admin@example.com", 5L, id, "Nuevo intento", null));
        }
        assertEquals(id, saved.get(id).getCurrentAttemptId());
        assertEquals(1, attemptRecords.size());
        verifyNoInteractions(client);
    }

    @Test
    void retryRevalidatesFinancialStateAndReplayingItsSourceNeverCreatesAThirdAttempt() {
        String id = persistence.prepare("admin@example.com", 5L, "Cancelar");
        when(client.refundPayment(any()))
                .thenThrow(new RefundRejectedException("cannot_refund_order", "Mercado Pago no permite reembolsar la orden en su estado actual"));
        when(client.getOrder("ORDTST123")).thenReturn(unchangedProviderOrder(Set.of()));
        dispatcher.dispatch("admin@example.com", id);
        when(client.getOrder("ORDTST123")).thenReturn(unchangedProviderOrder(Set.of("PAY123")));
        assertThrows(
                ExternalServiceException.class,
                () -> prepareRetry("admin@example.com", 5L, id, "Corregido"));
        assertEquals(1, attemptRecords.size());
        when(client.getOrder("ORDTST123")).thenReturn(unchangedProviderOrder(Set.of()));
        prepareRetry("admin@example.com", 5L, id, "Corregido");
        dispatcher.dispatch("admin@example.com", id);
        assertEquals(PaymentRefundStatus.REJECTED, saved.get(id).getStatus());
        String second = saved.get(id).getCurrentAttemptId();
        prepareRetry("admin@example.com", 5L, id, "Reenvio anterior");
        assertEquals(second, saved.get(id).getCurrentAttemptId());
        assertEquals(2, attemptRecords.size());
        prepareRetry("admin@example.com", 5L, second, "Tercer intento expreso");
        assertEquals(3, attemptRecords.size());
        assertEquals(3, saved.get(id).getAttemptNumber());
        assertThrows(
                BusinessConflictException.class,
                () -> prepareRetry("admin@example.com", 5L, id, "Peticion obsoleta"));
    }

    @Test
    void simultaneousRetryPreparationsProduceOnlyOneSuccessorUnderTheOrderLock() throws Exception {
        String id = persistence.prepare("admin@example.com", 5L, "Cancelar");
        when(client.refundPayment(any()))
                .thenThrow(new RefundRejectedException("cannot_refund_order", "Mercado Pago no permite reembolsar la orden en su estado actual"));
        when(client.getOrder("ORDTST123")).thenReturn(unchangedProviderOrder(Set.of()));
        dispatcher.dispatch("admin@example.com", id);
        ReentrantLock lock = new ReentrantLock();
        // Simulates the transaction-scoped write lock; MySQL integration remains pending.
        when(workflow.lockOrder(10L))
                .thenAnswer(
                        call -> {
                            lock.lock();
                            return order;
                        });
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> requests = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                requests.add(
                        executor.submit(
                                () -> {
                                    assertTrue(start.await(5, TimeUnit.SECONDS));
                                    try {
                                        return prepareRetry(
                                                "admin@example.com", 5L, id, "Causa corregida");
                                    } finally {
                                        if (lock.isHeldByCurrentThread()) lock.unlock();
                                    }
                                }));
            }
            start.countDown();
            for (var request : requests) assertEquals(id, request.get(10, TimeUnit.SECONDS));
            assertEquals(2, attemptRecords.size());
            assertEquals(2, saved.get(id).getAttemptNumber());
            assertEquals(
                    id,
                    attemptRecords.get(saved.get(id).getCurrentAttemptId()).getPreviousAttemptId());
            verify(client).refundPayment(any());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void failedCanonicalVerificationKeepsTheOutcomeUncertainAndTheSameRequestKey() {
        String id = persistence.prepare("admin@example.com", 5L, "Cancelar la compra");
        when(client.refundPayment(any()))
                .thenThrow(new RefundRejectedException("refund_amount_exceeds", "El importe solicitado supera el disponible para reembolso"));
        when(client.getOrder("ORDTST123")).thenThrow(new ExternalServiceException("Sin conexion"));
        assertThrows(
                ExternalServiceException.class,
                () -> dispatcher.dispatch("admin@example.com", id));
        assertEquals(PaymentRefundStatus.REQUESTED, saved.get(id).getStatus());
        assertNull(saved.get(id).getRejectionCode());
        doReturn(unchangedProviderOrder(Set.of("PAY123"))).when(client).getOrder("ORDTST123");
        assertThrows(
                ExternalServiceException.class,
                () -> dispatcher.dispatch("admin@example.com", id));
        assertEquals(PaymentRefundStatus.REQUESTED, saved.get(id).getStatus());
        assertNull(saved.get(id).getRejectedAt());
        assertEquals(PaymentStatus.REVIEW, order.getPaymentStatus());
    }

    @Test
    void aDifferentProviderResourceCannotBeUsedToVerifyARejection() {
        String id = persistence.prepare("admin@example.com", 5L, "Cancelar");
        when(client.refundPayment(any()))
                .thenThrow(new RefundRejectedException("transaction_not_found", "Mercado Pago rechazo el identificador de la transaccion"));
        var original = unchangedProviderOrder(Set.of());
        when(client.getOrder("ORDTST123"))
                .thenReturn(
                        new PaymentOrderReader.VerifiedOrder(
                                "ORDTST999",
                                original.reference(),
                                original.collectorId(),
                                original.currency(),
                                original.amount(),
                                original.liveMode(),
                                original.payments()));
        assertThrows(
                ExternalServiceException.class,
                () -> dispatcher.dispatch("admin@example.com", id));
        assertEquals(PaymentRefundStatus.REQUESTED, saved.get(id).getStatus());
        assertNull(saved.get(id).getRejectedAt());
    }

    @Test
    void changedRefundedAmountOrStaleFinancialDataCannotVerifyARejection() {
        String id = persistence.prepare("admin@example.com", 5L, "Cancelar");
        when(client.refundPayment(any()))
                .thenThrow(new RefundRejectedException("refund_amount_exceeds", "El importe solicitado supera el disponible para reembolso"));
        var original = unchangedProviderOrder(Set.of());
        var previous = original.payments().get(0);
        var changed =
                new PaymentOrderReader.VerifiedPayment(
                        previous.id(),
                        previous.reference(),
                        previous.collectorId(),
                        previous.currency(),
                        previous.amount(),
                        BigDecimal.TEN,
                        previous.status(),
                        previous.paymentType(),
                        previous.paymentMethod(),
                        previous.approvedAt(),
                        previous.updatedAt(),
                        previous.liveMode());
        when(client.getOrder("ORDTST123"))
                .thenReturn(
                        new PaymentOrderReader.VerifiedOrder(
                                original.id(),
                                original.reference(),
                                original.collectorId(),
                                original.currency(),
                                original.amount(),
                                original.liveMode(),
                                List.of(changed)));
        assertThrows(
                ExternalServiceException.class,
                () -> dispatcher.dispatch("admin@example.com", id));
        when(client.getOrder("ORDTST123")).thenReturn(original);
        payment.setProviderUpdatedAt(previous.updatedAt().plusSeconds(1));
        assertThrows(
                ExternalServiceException.class,
                () -> dispatcher.dispatch("admin@example.com", id));
        assertEquals(PaymentRefundStatus.REQUESTED, saved.get(id).getStatus());
        assertNull(saved.get(id).getRejectionCode());
        assertEquals(PaymentStatus.REVIEW, order.getPaymentStatus());
    }

    @Test
    void shippedPurchaseRequiresReturnResolutionBeforeARefundIsCreated() {
        order.setOrderStatus(OrderStatus.SHIPPED);
        doThrow(new BusinessConflictException("Recepcion pendiente"))
                .when(physicalReturns)
                .requireRefundReady(order);
        assertThrows(
                BusinessConflictException.class,
                () -> persistence.prepare("admin@example.com", 5L, "Reembolsar"));
        assertTrue(saved.isEmpty());
        assertEquals(PaymentStatus.PAID, order.getPaymentStatus());
        verifyNoInteractions(deliveries);
        doNothing().when(physicalReturns).requireRefundReady(order);
        persistence.prepare("admin@example.com", 5L, "Devolucion recibida");
        assertEquals(PaymentStatus.REVIEW, order.getPaymentStatus());
    }

    @Test
    void extraPaymentRefundDoesNotRequireReturningTheOriginalPurchase() {
        order.setOrderStatus(OrderStatus.DELIVERED);
        order.setProviderPaymentId("PAYORIGINAL");
        payment.setReviewReason(PaymentReviewReason.DUPLICATE_PAYMENT);
        persistence.prepare("admin@example.com", 5L, "Pago duplicado");
        verifyNoInteractions(physicalReturns, deliveries);
        assertEquals(PaymentStatus.PAID, order.getPaymentStatus());
    }

    @Test
    void refundRequestedBeforeDispatchPreventsTheShipmentTransition() {
        order.setOrderStatus(OrderStatus.CONFIRMED);
        order.setItemsOrder(
                List.of(new OrderItem(order, new ProductPhysical(), 1, BigDecimal.TEN)));
        persistence.prepare("admin@example.com", 5L, "Cancelar antes del envio");
        UserDao actors = mock(UserDao.class);
        when(actors.getUserByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        OrderShippingService shipping = mock(OrderShippingService.class);
        var orderInventory = new InventoryService(productLocks);
        OrderService lifecycle =
                new OrderService(
                        mock(OrderDao.class),
                        mock(OrderLookupDao.class),
                        actors,
                        workflow,
                        new ModelMapperConfig().modelMapper(),
                        shipping,
                        orderInventory,
                        List.of(new PhysicalProductOrderPreparation(orderInventory),
                                new DigitalProductOrderPreparation()));
        dispatcher = new RefundDispatcher(persistence, client, client);
        var fulfillment = new OrderFulfillmentService(
                actors, workflow, mock(OrderShipmentStatusDao.class), shipping, lifecycle);
        assertThrows(
                BusinessConflictException.class,
                () ->
                        fulfillment.updateOrderStatus(
                                "admin@example.com", 10L, OrderStatus.SHIPPED, "Despachar"));
        assertEquals(OrderStatus.CONFIRMED, order.getOrderStatus());
        assertEquals(PaymentStatus.REVIEW, order.getPaymentStatus());
        verifyNoInteractions(shipping);
    }

    @Test
    void refundingAnExtraPaymentDoesNotPauseTheOriginalPurchase() {
        order.setProviderPaymentId("PAYORIGINAL");
        payment.setReviewReason(PaymentReviewReason.DUPLICATE_PAYMENT);
        persistence.prepare("admin@example.com", 5L, "Pago duplicado");
        assertEquals(PaymentStatus.PAID, order.getPaymentStatus());
        assertEquals("PAYORIGINAL", order.getProviderPaymentId());
        assertTrue(order.isStockDeducted());
        verifyNoInteractions(deliveries);
    }

    @Test
    void remainingAmountIsCalculatedOnTheServerAndCannotChangeDuringRetries() {
        payment.setRefundedAmount(new BigDecimal("20.00"));
        payment.setReviewReason(PaymentReviewReason.PARTIAL_REFUND);
        String id = persistence.prepare("admin@example.com", 5L, "Devolver resto");
        assertEquals(new BigDecimal("80.00"), saved.get(id).getAmount());
        payment.setRefundedAmount(new BigDecimal("50.00"));
        assertThrows(
                BusinessConflictException.class,
                () -> dispatcher.dispatch("admin@example.com", id));
        verifyNoInteractions(client);
    }

    @Test
    void timeoutRetainsTheIntentAndRetryUsesTheSameRequest() {
        String id = persistence.prepare("admin@example.com", 5L, "Devolucion");
        when(client.refundPayment(any())).thenThrow(new ExternalServiceException("Timeout"));
        assertThrows(
                ExternalServiceException.class,
                () -> dispatcher.dispatch("admin@example.com", id));
        assertEquals(PaymentRefundStatus.REQUESTED, saved.get(id).getStatus());
        assertEquals(id, persistence.prepare("admin@example.com", 5L, "Reintento"));
        doReturn(new RefundGateway.RefundReceipt("REF123")).when(client).refundPayment(any());
        dispatcher.dispatch("admin@example.com", id);
        verify(client, times(2)).refundPayment(requestFor(saved.get(id)));
    }

    @Test
    void acceptanceAfterWebhookKeepsTheConfirmedRefundAndLinksItsAttempt() {
        String id = persistence.prepare("admin@example.com", 5L, "Devolucion");
        PaymentRefund refund = saved.get(id);
        Instant confirmedAt = Instant.now();
        when(client.refundPayment(any())).thenAnswer(call -> {
            refund.setStatus(PaymentRefundStatus.CONFIRMED);
            refund.setConfirmedAt(confirmedAt);
            payment.setRefundedAmount(refund.getAmount());
            return new RefundGateway.RefundReceipt("REF123");
        });

        dispatcher.dispatch("admin@example.com", id);
        dispatcher.dispatch("admin@example.com", id);

        assertEquals(PaymentRefundStatus.CONFIRMED, refund.getStatus());
        assertEquals(confirmedAt, refund.getConfirmedAt());
        assertEquals("REF123", refund.getProviderRefundId());
        assertEquals("REF123", attemptRecords.get(id).getProviderRefundId());
        assertEquals(PaymentRefundStatus.PROCESSING, attemptRecords.get(id).getStatus());
        verify(client).refundPayment(requestFor(refund));
    }

    @Test
    void lateOutcomeFromRejectedAttemptCannotChangeItsSuccessor() {
        String id = persistence.prepare("admin@example.com", 5L, "Devolucion");
        when(client.refundPayment(any()))
                .thenThrow(new RefundRejectedException("cannot_refund_order", "Mercado Pago no permite reembolsar la orden en su estado actual"));
        var remote = unchangedProviderOrder(Set.of());
        when(client.getOrder("ORDTST123")).thenReturn(remote);
        dispatcher.dispatch("admin@example.com", id);
        prepareRetry("admin@example.com", 5L, id, "Reintento manual");
        String successor = saved.get(id).getCurrentAttemptId();

        persistence.recordAcceptance(id, id, new RefundGateway.RefundReceipt("REF123"));
        persistence.recordRejection(id, id, new RefundRejectedException(
                "cannot_refund_order", "Mercado Pago no permite reembolsar la orden en su estado actual"), remote);

        assertEquals(PaymentRefundStatus.REJECTED, attemptRecords.get(id).getStatus());
        assertEquals(PaymentRefundStatus.REQUESTED, saved.get(id).getStatus());
        assertEquals(PaymentRefundStatus.REQUESTED, attemptRecords.get(successor).getStatus());
        assertNull(attemptRecords.get(successor).getProviderRefundId());
    }

    @Test
    void chargebacksUnpaidPaymentsInvalidReasonsAndWrongSellersCannotBeRefunded() {
        payment.setProviderStatus("charged_back");
        payment.setReviewReason(PaymentReviewReason.CHARGEBACK);
        assertThrows(
                BusinessConflictException.class,
                () -> persistence.prepare("admin@example.com", 5L, "Reclamo"));
        payment.setProviderStatus("pending");
        assertThrows(
                BusinessConflictException.class,
                () -> persistence.prepare("admin@example.com", 5L, "Reclamo"));
        assertThrows(
                InvalidRequestException.class,
                () -> persistence.prepare("admin@example.com", 5L, " "));
        payment.setProviderStatus("approved");
        payment.setReviewReason(PaymentReviewReason.NONE);
        properties.setCollectorId("100");
        assertThrows(
                BusinessConflictException.class,
                () -> persistence.prepare("admin@example.com", 5L, "Reclamo"));
        assertTrue(saved.isEmpty());
        verifyNoInteractions(client, deliveries);
    }

    @Test
    void supportAndClientsCannotRequestOrReadRefunds() {
        for (String role : List.of("SUPPORT", "CLIENT")) {
            admin.setRoles(new HashSet<>(Set.of(new Role(role))));
            assertThrows(
                    ForbiddenOperationException.class,
                    () -> persistence.prepare("admin@example.com", 5L, "Reembolso"));
            assertThrows(
                    ForbiddenOperationException.class,
                    () -> persistence.getProviderOrderId("admin@example.com", 5L));
            assertThrows(
                    ForbiddenOperationException.class,
                    () -> queries.getRefund("admin@example.com", 5L));
        }
        verifyNoInteractions(client, refunds);
    }

    @Test
    void acceptedRefundCanRemainProcessingWhenTheFinalProviderQueryFails() {
        PaymentRefundPersistence storage = mock(PaymentRefundPersistence.class);
        PaymentConfirmationService confirmations = mock(PaymentConfirmationService.class);
        var remote =
                new PaymentOrderReader.VerifiedOrder(
                        "ORDTST123",
                        "checkout",
                        "99",
                        "ARS",
                        new BigDecimal("100.00"),
                        false,
                        List.of());
        when(storage.getProviderOrderId("admin@example.com", 5L)).thenReturn("ORDTST123");
        when(storage.prepare("admin@example.com", 5L, "Devolver")).thenReturn("request");
        var dispatch = new RefundGateway.RefundRequest("ORDTST123", "PAY123", BigDecimal.TEN, "attempt");
        when(storage.pendingDispatch("admin@example.com", "request")).thenReturn(dispatch);
        when(client.getOrder("ORDTST123"))
                .thenReturn(remote)
                .thenThrow(new ExternalServiceException("Proveedor no disponible"));
        when(confirmations.applyOrder(remote)).thenReturn(List.of());
        PaymentRefundResponseDTO response = new PaymentRefundResponseDTO();
        response.setStatus(PaymentRefundStatus.PROCESSING);
        queries = mock(PaymentRefundQueryService.class);
        when(queries.getRefundById("admin@example.com", 5L, "request")).thenReturn(response);
        var service = new PaymentRefundService(storage, queries, client, confirmations, new RefundDispatcher(storage, client, client));
        assertEquals(
                PaymentRefundStatus.PROCESSING,
                service.refund("admin@example.com", 5L, "Devolver").getStatus());
        var sequence = inOrder(storage, client, confirmations, queries);
        sequence.verify(storage).getProviderOrderId("admin@example.com", 5L);
        sequence.verify(client).getOrder("ORDTST123");
        sequence.verify(confirmations).applyOrder(remote);
        sequence.verify(storage).prepare("admin@example.com", 5L, "Devolver");
        sequence.verify(storage).pendingDispatch("admin@example.com", "request");
        sequence.verify(client).refundPayment(dispatch);
        sequence.verify(storage).recordAcceptance(
                "request", "attempt", new RefundGateway.RefundReceipt("REF123"));
        sequence.verify(client).getOrder("ORDTST123");
        sequence.verify(queries).getRefundById("admin@example.com", 5L, "request");
    }

    @Test
    void unauthorizedRefundNeverQueriesMercadoPago() {
        PaymentRefundPersistence storage = mock(PaymentRefundPersistence.class);
        when(storage.getProviderOrderId("client@example.com", 5L))
                .thenThrow(new ForbiddenOperationException());
        var service =
                new PaymentRefundService(storage, queries, client, mock(PaymentConfirmationService.class), new RefundDispatcher(storage, client, client));
        assertThrows(
                ForbiddenOperationException.class,
                () -> service.refund("client@example.com", 5L, "Devolver"));
        verifyNoInteractions(client);
    }

    @Test
    void confirmedRequestsNeverSendAnotherRefund() {
        String id = persistence.prepare("admin@example.com", 5L, "Reembolso");
        saved.get(id).setStatus(PaymentRefundStatus.CONFIRMED);
        payment.setProviderStatus("refunded");
        payment.setRefundedAmount(payment.getAmount());
        dispatcher.dispatch("admin@example.com", id);
        verifyNoInteractions(client);
    }

    private ItemRefundRequestDTO partial(UUID reference, int quantity) {
        var line = new ItemRefundLineRequestDTO();
        line.setOrderItemId(20L);
        line.setQuantity(quantity);
        var request = new ItemRefundRequestDTO();
        request.setReference(reference);
        request.setReason("Devolver unidades");
        request.setItems(List.of(line));
        return request;
    }

    private ProductPhysical physicalLine() {
        var product = new ProductPhysical();
        product.setIdProduct(4L);
        product.setStockProduct(3);
        var item = new OrderItem(order, product, 3, new BigDecimal("25.00"));
        item.setIdOrderItem(20L);
        order.setItemsOrder(List.of(item));
        when(productLocks.lockProduct(4L)).thenReturn(product);
        return product;
    }

    @Test
    void itemRefundUsesHistoricalPriceAndRestoresOnlySelectedUnitsOnce() {
        var product = physicalLine();
        product.setPriceProduct(new BigDecimal("999.00"));
        UUID reference = UUID.randomUUID();
        String id = persistence.prepareItems("admin@example.com", 5L, partial(reference, 2));
        assertEquals(new BigDecimal("50.00"), saved.get(id).getAmount());
        assertEquals(5, product.getStockProduct());
        var item = order.getItemsOrder().get(0);
        assertEquals(3, item.getAmountOrderItem());
        assertEquals(2, item.getCanceledQuantity());
        assertEquals(1, item.getFulfillmentQuantity());
        assertEquals(0, item.getRefundedQuantity());
        assertEquals(2, item.getRefundRequestedQuantity());
        assertEquals(id, persistence.prepareItems("admin@example.com", 5L, partial(reference, 2)));
        assertEquals(5, product.getStockProduct());
        assertEquals(1, attemptRecords.size());
        verify(deliveries).revokeItems(order, Set.of(20L));
        verify(deliveries, never()).revokeOrder(any());
        var dto = queries.getRefundById("admin@example.com", 5L, id);
        assertTrue(dto.isItemized());
        assertEquals(2, dto.getItems().get(0).getQuantity());
    }

    @Test
    void itemRefundRejectsOversizedForeignDuplicateAndChangedReplay() {
        var product = physicalLine();
        assertThrows(
                BusinessConflictException.class,
                () ->
                        persistence.prepareItems(
                                "admin@example.com", 5L, partial(UUID.randomUUID(), 4)));
        var foreign = partial(UUID.randomUUID(), 1);
        foreign.getItems().get(0).setOrderItemId(99L);
        assertThrows(
                InvalidRequestException.class,
                () -> persistence.prepareItems("admin@example.com", 5L, foreign));
        var duplicate = partial(UUID.randomUUID(), 1);
        duplicate.setItems(List.of(duplicate.getItems().get(0), duplicate.getItems().get(0)));
        assertThrows(
                InvalidRequestException.class,
                () -> persistence.prepareItems("admin@example.com", 5L, duplicate));
        assertEquals(3, product.getStockProduct());
        UUID reference = UUID.randomUUID();
        persistence.prepareItems("admin@example.com", 5L, partial(reference, 1));
        assertThrows(
                BusinessConflictException.class,
                () -> persistence.prepareItems("admin@example.com", 5L, partial(reference, 2)));
        assertThrows(
                BusinessConflictException.class,
                () ->
                        persistence.prepareItems(
                                "admin@example.com", 5L, partial(UUID.randomUUID(), 1)));
    }

    @Test
    void itemRefundAfterShipmentDoesNotRestoreStockAndRequiresReceipt() {
        var product = physicalLine();
        order.setOrderStatus(OrderStatus.SHIPPED);
        persistence.prepareItems("admin@example.com", 5L, partial(UUID.randomUUID(), 1));
        verify(physicalReturns).requireItemRefundReady(order, order.getItemsOrder().get(0), 1);
        assertEquals(3, product.getStockProduct());
        assertEquals(0, order.getItemsOrder().get(0).getCanceledQuantity());
        assertEquals(OrderStatus.SHIPPED, order.getOrderStatus());
    }

    @Test
    void subsequentPartialsCannotRefundTheSameUnitsAndFullRefundUsesRemainingMoney() {
        var product = physicalLine();
        String first =
                persistence.prepareItems("admin@example.com", 5L, partial(UUID.randomUUID(), 2));
        saved.get(first).setStatus(PaymentRefundStatus.CONFIRMED);
        payment.setRefundedAmount(new BigDecimal("50.00"));
        order.setPaymentStatus(PaymentStatus.PARTIALLY_REFUNDED);
        assertThrows(
                BusinessConflictException.class,
                () ->
                        persistence.prepareItems(
                                "admin@example.com", 5L, partial(UUID.randomUUID(), 2)));
        String second =
                persistence.prepareItems("admin@example.com", 5L, partial(UUID.randomUUID(), 1));
        assertEquals(new BigDecimal("25.00"), saved.get(second).getAmount());
        assertEquals(6, product.getStockProduct());
        saved.get(second).setStatus(PaymentRefundStatus.CONFIRMED);
        payment.setRefundedAmount(new BigDecimal("75.00"));
        order.setPaymentStatus(PaymentStatus.PARTIALLY_REFUNDED);
        String full =
                persistence.prepare("admin@example.com", 5L, "Devolver el saldo incluido envio");
        assertFalse(saved.get(full).isItemized());
        assertEquals(new BigDecimal("25.00"), saved.get(full).getAmount());
        assertEquals(3, saved.size());
    }

    @Test
    void canceledOrderWithVerifiedChargebackRecoveryCanRequestRefundWithoutResumingPurchase() {
        payment.setProviderStatus("charged_back");
        payment.setProviderStatusDetail("reimbursed");
        payment.setReviewReason(PaymentReviewReason.LATE_APPROVAL);
        order.setOrderStatus(OrderStatus.CANCELED);
        order.setPaymentStatus(PaymentStatus.REVIEW);
        String id =
                persistence.prepare(
                        "admin@example.com", 5L, "Devolver dinero recuperado del contracargo");
        dispatcher.dispatch("admin@example.com", id);
        assertEquals(PaymentRefundStatus.PROCESSING, saved.get(id).getStatus());
        assertEquals(OrderStatus.CANCELED, order.getOrderStatus());
        assertEquals(PaymentStatus.REVIEW, order.getPaymentStatus());
        verify(client).refundPayment(requestFor(saved.get(id)));
    }

    private String prepareRetry(String email, Long paymentId, String attemptId, String reason) {
        return persistence.prepareRetry(email, paymentId, attemptId, reason, client.getOrder("ORDTST123"));
    }

    private RefundGateway.RefundRequest requestFor(PaymentRefund refund) {
        return new RefundGateway.RefundRequest(
                refund.getProviderOrderId(), refund.getPayment().getProviderPaymentId(),
                refund.getAmount(), refund.getCurrentAttemptId());
    }
}
