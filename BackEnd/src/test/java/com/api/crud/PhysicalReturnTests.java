package com.api.crud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.api.crud.DTO.*;
import com.api.crud.config.ModelMapperConfig;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.entity.Order;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.*;
import com.api.crud.services.InventoryService;
import com.api.crud.services.PhysicalReturnService;
import com.api.crud.services.ReplacementShipmentService;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.*;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.*;

class PhysicalReturnTests {
    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private PhysicalReturnDao returns;
    private OrderWorkflowDao workflow;
    private ProductLockDao productLocks;
    private PhysicalReturnService service;
    private ReplacementShipmentService replacementService;
    private ReplacementShipmentDao replacements;
    private UserModel actor;
    private Order order;
    private ProductPhysical product;
    private PhysicalReturn saved;

    @AfterAll
    static void closeValidators() {
        VALIDATORS.close();
    }

    @BeforeEach
    void setUp() {
        returns = mock(PhysicalReturnDao.class);
        workflow = mock(OrderWorkflowDao.class);
        productLocks = mock(ProductLockDao.class);
        replacements = mock(ReplacementShipmentDao.class);
        UserDao users = mock(UserDao.class);
        actor = new UserModel();
        actor.setId(7L);
        actor.setRoles(Set.of(new Role("ADMIN")));
        when(users.getUserByEmail("admin@example.com")).thenReturn(Optional.of(actor));
        product = new ProductPhysical();
        product.setIdProduct(4L);
        product.setStockProduct(3);
        order = new Order();
        order.setIdOrder(10L);
        order.setOrderStatus(OrderStatus.DELIVERED);
        order.setPaymentStatus(PaymentStatus.PAID);
        order.setStockDeducted(true);
        OrderItem item = new OrderItem(order, product, 2, BigDecimal.TEN);
        item.setIdOrderItem(20L);
        order.setItemsOrder(List.of(item));
        when(workflow.lockOrder(10L)).thenReturn(order);
        when(productLocks.lockProduct(4L)).thenReturn(product);
        when(returns.getByOrderId(10L)).thenAnswer(call -> Optional.ofNullable(saved));
        doAnswer(
                        call -> {
                            saved = call.getArgument(0);
                            saved.setId(30L);
                            return null;
                        })
                .when(returns)
                .save(any());
        service =
                new PhysicalReturnService(
                        returns,
                        workflow,
                        users,
                        new ModelMapperConfig().modelMapper(),
                        VALIDATORS.getValidator(),
                        new InventoryService(productLocks),
                        replacements);
        replacementService = new ReplacementShipmentService(replacements, returns, mock(OrderLookupDao.class),
                workflow, users, new InventoryService(productLocks));
    }

    @Test
    void replacementReservesOnceAndBlocksRefundOfTheSameUnitUntilCanceled() {
        order.setDeliveryMethod(DeliveryMethod.SHIPPING);
        order.setShippingAddress(new OrderShippingAddress());
        service.request("admin@example.com", 10L, "Producto roto");
        service.receive("admin@example.com", 10L, receipt(1, 0));
        List<ReplacementShipment> savedShipments = new ArrayList<>();
        when(replacements.findByOrderId(10L)).thenReturn(savedShipments);
        when(replacements.save(any(ReplacementShipment.class))).thenAnswer(call -> {
            ReplacementShipment shipment = call.getArgument(0);
            shipment.setId(1L);
            savedShipments.add(shipment);
            return shipment;
        });
        var request = new ReplacementShipmentRequest(UUID.randomUUID(), 20L, 1,
                "Correo", "123", null, "Producto roto");
        replacementService.create("admin@example.com", 10L, request);
        replacementService.create("admin@example.com", 10L, request);
        assertEquals(2, product.getStockProduct());
        assertEquals(1, savedShipments.size());
        assertThrows(BusinessConflictException.class,
                () -> service.requireItemRefundReady(order, order.getItemsOrder().get(0), 1));

        when(replacements.findById(1L)).thenReturn(Optional.of(savedShipments.get(0)));
        replacementService.changeStatus("admin@example.com", 10L, 1L, ReplacementShipmentStatus.CANCELED);
        replacementService.changeStatus("admin@example.com", 10L, 1L, ReplacementShipmentStatus.CANCELED);
        assertEquals(3, product.getStockProduct());
        assertDoesNotThrow(() -> service.requireItemRefundReady(order, order.getItemsOrder().get(0), 1));
        assertEquals(OrderStatus.DELIVERED, order.getOrderStatus());
        assertEquals(PaymentStatus.PAID, order.getPaymentStatus());
    }

    private PhysicalReturnReceiveRequestDTO receipt(int received, int restocked) {
        PhysicalReturnItemRequestDTO line = new PhysicalReturnItemRequestDTO();
        line.setOrderItemId(20L);
        line.setReceivedQuantity(received);
        line.setRestockedQuantity(restocked);
        PhysicalReturnReceiveRequestDTO request = new PhysicalReturnReceiveRequestDTO();
        request.setReason("Inspeccion: una unidad danada");
        request.setItems(List.of(line));
        return request;
    }

    @Test
    void fullReturnRestocksOnlySaleableQuantityOnceAndKeepsDeliveryAndPaymentHistory() {
        assertThrows(BusinessConflictException.class, () -> service.requireRefundReady(order));
        var request = service.request("admin@example.com", 10L, " Devolucion acordada ");
        assertEquals(10L, request.getOrderId());
        assertEquals("Devolucion acordada", request.getReason());
        service.request("admin@example.com", 10L, "Reintento");
        verify(returns).save(any());
        assertThrows(BusinessConflictException.class, () -> service.requireRefundReady(order));
        var result = service.receive("admin@example.com", 10L, receipt(2, 1));
        assertEquals(PhysicalReturnStatus.RECEIVED, result.getStatus());
        assertEquals(7L, result.getResolvedBy());
        assertNotNull(result.getResolvedAt());
        assertEquals(1, result.getItems().get(0).getRestockedQuantity());
        assertEquals(4, product.getStockProduct());
        assertThrows(BusinessConflictException.class,
                () -> service.receive("admin@example.com", 10L, receipt(2, 1)));
        assertEquals(4, product.getStockProduct());
        assertEquals(OrderStatus.DELIVERED, order.getOrderStatus());
        assertEquals(PaymentStatus.PAID, order.getPaymentStatus());
        assertDoesNotThrow(() -> service.requireRefundReady(order));
        verify(workflow, times(2)).saveAudit(any());
    }

    @Test
    void damagedReturnCanBeReceivedWithoutRestocking() {
        service.request("admin@example.com", 10L, "Danado");
        service.receive("admin@example.com", 10L, receipt(2, 0));
        assertEquals(3, product.getStockProduct());
        assertEquals(PhysicalReturnStatus.RECEIVED, saved.getStatus());
    }

    @Test
    void foreignDuplicateOrExcessQuantitiesAreRejectedBeforeStockChanges() {
        service.request("admin@example.com", 10L, "Devolucion");
        assertThrows(
                InvalidRequestException.class,
                () -> service.receive("admin@example.com", 10L, receipt(3, 1)));
        assertThrows(
                InvalidRequestException.class,
                () -> service.receive("admin@example.com", 10L, receipt(2, 3)));
        var foreign = receipt(2, 1);
        foreign.getItems().get(0).setOrderItemId(99L);
        assertThrows(
                InvalidRequestException.class,
                () -> service.receive("admin@example.com", 10L, foreign));
        var duplicate = receipt(2, 1);
        duplicate.setItems(List.of(duplicate.getItems().get(0), duplicate.getItems().get(0)));
        assertThrows(
                InvalidRequestException.class,
                () -> service.receive("admin@example.com", 10L, duplicate));
        assertEquals(3, product.getStockProduct());
        assertEquals(PhysicalReturnStatus.REQUESTED, saved.getStatus());
        verify(productLocks, never()).lockProduct(anyLong());
    }

    @Test
    void changedReceiptCannotRestockAgainAndOverflowIsRejected() {
        service.request("admin@example.com", 10L, "Devolucion");
        product.setStockProduct(Integer.MAX_VALUE);
        assertThrows(
                BusinessConflictException.class,
                () -> service.receive("admin@example.com", 10L, receipt(2, 1)));
        assertEquals(PhysicalReturnStatus.REQUESTED, saved.getStatus());
        product.setStockProduct(3);
        service.receive("admin@example.com", 10L, receipt(2, 1));
        assertThrows(
                BusinessConflictException.class,
                () -> service.receive("admin@example.com", 10L, receipt(2, 2)));
        assertEquals(4, product.getStockProduct());
    }

    @Test
    void explicitWaiverAllowsRefundWithoutRestockingAndKeepsItsReason() {
        service.request("admin@example.com", 10L, "Devolucion");
        assertThrows(
                InvalidRequestException.class, () -> service.waive("admin@example.com", 10L, " "));
        var result =
                service.waive("admin@example.com", 10L, "Producto destruido: no solicitar retorno");
        service.waive("admin@example.com", 10L, "Reintento");
        assertEquals(PhysicalReturnStatus.WAIVED, result.getStatus());
        assertTrue(result.getResolutionReason().contains("destruido"));
        assertDoesNotThrow(() -> service.requireRefundReady(order));
        assertThrows(
                BusinessConflictException.class,
                () -> service.receive("admin@example.com", 10L, receipt(2, 1)));
        assertEquals(3, product.getStockProduct());
        verify(productLocks, never()).lockProduct(anyLong());
        verify(workflow, times(2)).saveAudit(any());
    }

    @Test
    void unshippedOrDigitalOrdersDoNotRequireAPhysicalReturnButCannotCreateOne() {
        order.setOrderStatus(OrderStatus.CONFIRMED);
        assertDoesNotThrow(() -> service.requireRefundReady(order));
        assertThrows(
                BusinessConflictException.class,
                () -> service.request("admin@example.com", 10L, "Devolver"));
        order.setOrderStatus(OrderStatus.DELIVERED);
        order.getItemsOrder().get(0).setProductOrderItem(new ProductDigital());
        assertDoesNotThrow(() -> service.requireRefundReady(order));
        assertThrows(
                BusinessConflictException.class,
                () -> service.request("admin@example.com", 10L, "Devolver"));
    }

    @Test
    void supportCanReadButCannotResolveAndClientsCannotRead() {
        service.request("admin@example.com", 10L, "Devolver");
        actor.setRoles(Set.of(new Role("SUPPORT")));
        assertEquals(30L, service.get("admin@example.com", 10L).getId());
        assertThrows(
                ForbiddenOperationException.class,
                () -> service.receive("admin@example.com", 10L, receipt(2, 1)));
        assertThrows(
                ForbiddenOperationException.class,
                () -> service.waive("admin@example.com", 10L, "Excepcion"));
        actor.setRoles(Set.of(new Role("CLIENT")));
        assertThrows(
                ForbiddenOperationException.class, () -> service.get("admin@example.com", 10L));
    }

    @Test
    void partialReceiptClosesReceptionAndLimitsRefundToReceivedUnits() {
        service.request("admin@example.com", 10L, "Devolucion por etapas");
        service.receive("admin@example.com", 10L, receipt(1, 1));
        assertEquals(4, product.getStockProduct());
        var item = order.getItemsOrder().get(0);
        assertDoesNotThrow(() -> service.requireItemRefundReady(order, item, 1));
        assertThrows(
                BusinessConflictException.class,
                () -> service.requireItemRefundReady(order, item, 2));
        assertThrows(BusinessConflictException.class, () -> service.requireRefundReady(order));
        assertThrows(BusinessConflictException.class,
                () -> service.receive("admin@example.com", 10L, receipt(2, 1)));
        assertEquals(4, product.getStockProduct());
        assertEquals(1, saved.getItems().size());
        assertEquals(1, saved.getItems().get(0).getReceivedQuantity());
    }

    @Test
    void waiverAfterPartialReceiptPreservesRestockingAndAllowsRemainingRefund() {
        service.request("admin@example.com", 10L, "Devolver");
        service.receive("admin@example.com", 10L, receipt(1, 1));
        service.waive("admin@example.com", 10L, "No exigir el retorno de la unidad restante");
        assertEquals(1, saved.getItems().size());
        assertEquals(4, product.getStockProduct());
        assertDoesNotThrow(
                () -> service.requireItemRefundReady(order, order.getItemsOrder().get(0), 2));
        assertThrows(
                BusinessConflictException.class,
                () -> service.receive("admin@example.com", 10L, receipt(2, 2)));
    }

    @Test
    void lostChargebackStillAllowsRecordingActualMerchandiseReturnWithoutASecondRefund() {
        order.setPaymentStatus(PaymentStatus.CHARGED_BACK);
        service.request("admin@example.com", 10L, "Retorno posterior al contracargo");
        service.receive("admin@example.com", 10L, receipt(2, 1));
        assertEquals(4, product.getStockProduct());
        assertEquals(PaymentStatus.CHARGED_BACK, order.getPaymentStatus());
        assertEquals(OrderStatus.DELIVERED, order.getOrderStatus());
    }

    @Test
    void listFiltersExistingReturnStatesAndKeepsTheResponseSummarized() {
        service.request("admin@example.com", 10L, "Devolver una parte");
        var page = PageRequest.of(0, 20);
        when(returns.getReturns(PhysicalReturnStatus.REQUESTED, page))
                .thenReturn(new PageImpl<>(List.of(saved), page, 1));
        actor.setRoles(Set.of(new Role("SUPPORT")));
        var result = service.getReturns("admin@example.com", PhysicalReturnStatus.REQUESTED, page);
        assertEquals(1, result.getTotalElements());
        assertEquals(10L, result.getContent().get(0).getOrderId());
        assertEquals(PhysicalReturnStatus.REQUESTED, result.getContent().get(0).getStatus());
        assertThrows(
                InvalidRequestException.class,
                () -> service.getReturns("admin@example.com", null, PageRequest.of(0, 101)));
        actor.setRoles(Set.of(new Role("CLIENT")));
        assertThrows(
                ForbiddenOperationException.class,
                () -> service.getReturns("admin@example.com", null, page));
    }
}
