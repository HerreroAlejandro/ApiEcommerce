package com.api.crud.services;

import com.api.crud.DTO.*;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.*;

import jakarta.annotation.PostConstruct;

import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class OrderService {

    private final OrderDao orderDao;

    private final OrderLookupDao orderLookup;

    private final UserDao userDao;

    private final OrderWorkflowDao workflow;

    private final ModelMapper mapper;

    private final OrderShippingService shipping;

    private final InventoryService inventory;

    private final Map<ProductType, ProductOrderPreparation> productPreparations;

    @Value("${orders.expiration.reservation-minutes:30}")
    private long reservationMinutes = 30;

    @Value("${orders.reservation.max-pending-per-customer:3}")
    private int maxPendingOrders = 3;

    public OrderService(
            OrderDao orderDao,
            OrderLookupDao orderLookup,
            UserDao userDao,
            OrderWorkflowDao workflow,
            ModelMapper mapper,
            OrderShippingService shipping,
            InventoryService inventory,
            List<ProductOrderPreparation> productPreparations) {
        this.orderDao = orderDao;
        this.orderLookup = orderLookup;
        this.userDao = userDao;
        this.workflow = workflow;
        this.mapper = mapper;
        this.shipping = shipping;
        this.inventory = inventory;
        this.productPreparations = productPreparations.stream()
                .collect(Collectors.toUnmodifiableMap(ProductOrderPreparation::type, Function.identity()));
    }

    @PostConstruct
    void validateOrderConfiguration() {
        if (reservationMinutes < 1) {
            throw new IllegalStateException("La reserva debe durar al menos un minuto");
        }
        if (maxPendingOrders < 1)
            throw new IllegalStateException("El limite de ordenes pendientes debe ser al menos 1");
    }

    private UserModel user(String email) {
        return userDao.getUserByEmail(email).orElseThrow(() -> new UnauthenticatedException());
    }

    private Order owned(String email, Long id) {
        long userId = user(email).getId();
        return orderLookup.getOrderById(id)
                .filter(
                        order ->
                                order.getUserOrder() != null
                                        && order.getUserOrder().getId() == userId)
                .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada"));
    }

    private ApplicationException conflict(String message) {
        return new BusinessConflictException(message);
    }

    public ShippingRateDTO getShippingRate() {
        return new ShippingRateDTO(shipping.getFlatRate());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public OrderDetailDTO createMyOrder(String email, OrderCreateRequestDTO request) {
        UserModel buyer = user(email);
        workflow.lockUser(buyer.getId());
        // Read after acquiring the customer lock: concurrent purchases must see the last commit.
        LocalDateTime now = LocalDateTime.now();
        if (workflow.getActivePendingOrderCount(
                        buyer.getId(), now, now.minusMinutes(reservationMinutes))
                >= maxPendingOrders)
            throw conflict(
                    "Alcanzo el limite de "
                            + maxPendingOrders
                            + " ordenes pendientes de pago. Pague o cancele una orden, o espere su"
                            + " vencimiento.");
        Cart cart = workflow.lockCart(buyer.getId()).orElseThrow(() -> conflict("Carrito vacio"));
        if (!cart.isActive()) throw conflict("Carrito deshabilitado");
        if (cart.getItemsCart().isEmpty()) throw conflict("Carrito vacio");
        Order order = new Order();
        boolean requiresShipping =
                cart.getItemsCart().stream()
                        .anyMatch(item -> item.getProductCartItem().requiresShipping());
        shipping.prepare(order, request, requiresShipping);
        order.setDeliveryMethod(
                requiresShipping ? DeliveryMethod.SHIPPING : DeliveryMethod.DIGITAL_DOWNLOAD);
        order.setUserOrder(buyer);
        order.setPurchaseDateOrder(LocalDateTime.now());
        order.setExpiresAt(order.getPurchaseDateOrder().plusMinutes(reservationMinutes));
        OrderTransitions.initializeOnline(order);
        List<OrderItem> purchased = new ArrayList<>();
        Map<Long, Long> quantitiesByProduct = new HashMap<>();
        BigDecimal total = BigDecimal.ZERO;
        List<CartItem> sorted =
                cart.getItemsCart().stream()
                        .sorted(
                                Comparator.comparing(
                                        item -> item.getProductCartItem().getIdProduct()))
                        .toList();
        for (CartItem item : sorted) {
            int amount = item.getAmountCartItem();
            Product product = inventory.lockProduct(item.getProductCartItem().getIdProduct());
            long quantity = quantitiesByProduct.merge(
                    product.getIdProduct(), (long) amount, Long::sum);
            ProductPurchaseRules.requireAllowedQuantity(product, quantity);
            if (amount <= 0 || !product.isActive())
                throw conflict("Producto o cantidad no disponible");
            OrderItem line = new OrderItem(order, product, amount, product.getPriceProduct());
            line.setProductName(product.getNameProduct());
            ProductType type = product.getType();
            ProductOrderPreparation preparation = type == null ? null : productPreparations.get(type);
            if (preparation == null) throw conflict("Producto no disponible para la compra");
            preparation.prepare(line);
            purchased.add(line);
            total = total.add(line.getSubtotal());
        }
        BigDecimal grandTotal = total.add(order.getShippingCost());
        if (grandTotal.compareTo(new BigDecimal("99999999.99")) > 0)
            throw conflict("Total fuera del limite admitido");
        order.setItemsOrder(purchased);
        order.setItemsSubtotal(total);
        order.setTotalOrder(grandTotal);
        order.setStockDeducted(true);
        orderDao.saveOrder(order);
        cart.getItemsCart().clear();
        workflow.flush();
        OrderAudit.record(workflow, order, buyer, "CREATE", null, "PENDING", "Compra desde el carrito");
        return mapper.map(order, OrderDetailDTO.class);
    }

    @Transactional
    public void cancelMyOrder(String email, Long id, String reason) {
        String motive = OrderAudit.requireReason(reason);
        UserModel actor = user(email);
        // Check ownership before locking or revealing the order state.
        owned(email, id);
        Order order = workflow.lockOrder(id);
        if (order.getUserOrder() == null || order.getUserOrder().getId() != actor.getId()) {
            throw new ResourceNotFoundException("Orden no encontrada");
        }
        if (order.getOrderStatus() == OrderStatus.CANCELED) return;
        if (!OrderTransitions.isUnpaidPendingOrder(order)) {
            throw conflict("Esta orden no admite cancelacion por el cliente");
        }
        cancelLockedOrder(order, actor, motive);
    }

    @Transactional
    public void cancelAdminOrder(String email, Long id, String reason) {
        UserModel actor = user(email);
        Order order = workflow.lockOrder(id);
        cancelLockedOrder(order, actor, OrderAudit.requireReason(reason));
    }

    // The caller has already authorized cancellation and locked the order.
    @Transactional(propagation = Propagation.MANDATORY)
    void cancelLockedOrder(Order order, UserModel actor, String reason) {
        if (order.getOrderStatus() == OrderStatus.CANCELED) return;
        OrderTransitions.requireCancellation(order);
        inventory.releaseReservation(order);
        String before = order.getOrderStatus().name();
        OrderTransitions.cancel(order);
        OrderAudit.record(workflow, order, actor, "CANCEL", before, "CANCELED", reason);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelRefundedOrder(Order order) {
        // The provider confirmation already holds this order's write lock.
        if (order.getPaymentStatus() == PaymentStatus.REFUNDED
                && OrderTransitions.isBeforeDispatch(order)) {
            cancelLockedOrder(
                    order,
                    null,
                    order.getSalesChannel() == SalesChannel.IN_STORE
                            ? "Cancelacion por reembolso total presencial registrado"
                            : "Cancelacion por reembolso total verificado del proveedor");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelChargebackOrder(Order order) {
        if (!OrderTransitions.isBeforeDispatch(order)) return;
        inventory.releaseReservation(order);
        String before = order.getOrderStatus().name();
        OrderTransitions.cancelForChargeback(order);
        order.getItemsOrder().forEach(item -> item.setCanceledQuantity(item.getAmountOrderItem()));
        OrderAudit.record(
                workflow,
                order,
                null,
                "CHARGEBACK_FULFILLMENT_CANCELED",
                before,
                "CANCELED",
                "Entrega cancelada por contracargo verificado; el caso financiero sigue separado");
    }

    @Transactional
    public void updatePaymentStatus(String email, Long id, PaymentStatus status, String reason) {
        OrderAudit.requireReason(reason);
        if (status == null) throw new InvalidRequestException("Estado requerido");
        user(email);
        workflow.lockOrder(id);
        throw conflict(
                "Los pagos online se verifican con Mercado Pago; las ventas presenciales se"
                        + " registran en /admin/store-sales y sus devoluciones en"
                        + " /admin/store-sales/{orderId}/refund");
    }
}
