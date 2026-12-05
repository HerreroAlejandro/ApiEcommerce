package com.api.crud.services;

import com.api.crud.DTO.*;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.*;

import jakarta.annotation.PostConstruct;

import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class OrderService {

    private final OrderDao orderDao;

    private final UserDao userDao;

    private final OrderWorkflowDao workflow;

    private final ModelMapper mapper;

    private final DigitalDeliveryService digitalDeliveries;

    private final OrderShippingService shipping;

    private final PaymentDao payments;

    @org.springframework.beans.factory.annotation.Autowired
    private PhysicalReturnDao physicalReturns;

    @Value("${orders.expiration.reservation-minutes:30}")
    private long reservationMinutes = 30;

    @Value("${orders.reservation.max-pending-per-customer:3}")
    private int maxPendingOrders = 3;

    public OrderService(
            OrderDao orderDao,
            UserDao userDao,
            OrderWorkflowDao workflow,
            ModelMapper mapper,
            DigitalDeliveryService digitalDeliveries,
            OrderShippingService shipping,
            PaymentDao payments) {
        this.orderDao = orderDao;
        this.userDao = userDao;
        this.workflow = workflow;
        this.mapper = mapper;
        this.digitalDeliveries = digitalDeliveries;
        this.shipping = shipping;
        this.payments = payments;
    }

    @PostConstruct
    void validateOrderConfiguration() {
        if (reservationMinutes < 1) {
            throw new IllegalStateException("La reserva debe durar al menos un minuto");
        }
        if (maxPendingOrders < 1)
            throw new IllegalStateException("El limite de ordenes pendientes debe ser al menos 1");
    }

    public List<Long> getExpiredOrderIds(LocalDateTime now, long afterId) {
        return workflow.getExpiredOrderIds(now, now.minusMinutes(reservationMinutes), afterId, 100);
    }

    @Transactional
    public boolean expireOrder(Long id) {
        Order order = workflow.lockOrder(id);
        return expireReservedOrder(order);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public boolean expireReservedOrder(Order order) {
        // Payment reconciliation already holds the lock; do not refresh pending changes.
        if (!isDue(order, LocalDateTime.now())) return false;
        if (order.getExpiresAt() == null) {
            order.setExpiresAt(order.getPurchaseDateOrder().plusMinutes(reservationMinutes));
        }
        restoreStock(order);
        order.setOrderStatus(OrderStatus.EXPIRED);
        audit(
                order,
                null,
                "EXPIRE",
                "PENDING",
                "EXPIRED",
                "Vencimiento automatico de la reserva sin pago");
        return true;
    }

    private boolean isDue(Order order, LocalDateTime now) {
        if (order.getSalesChannel() != SalesChannel.ONLINE
                || order.getOrderStatus() != OrderStatus.PENDING
                || (order.getPaymentStatus() != PaymentStatus.PENDING
                        && order.getPaymentStatus() != PaymentStatus.FAILED)) {
            return false;
        }
        LocalDateTime deadline = order.getExpiresAt();
        if (deadline == null && order.getPurchaseDateOrder() != null) {
            deadline = order.getPurchaseDateOrder().plusMinutes(reservationMinutes);
        }
        return deadline != null && !deadline.isAfter(now);
    }

    private UserModel user(String email) {
        return userDao.getUserByEmail(email).orElseThrow(() -> new UnauthenticatedException());
    }

    private Order owned(String email, Long id) {
        long userId = user(email).getId();
        return orderDao.getOrderById(id)
                .filter(
                        order ->
                                order.getUserOrder() != null
                                        && order.getUserOrder().getId() == userId)
                .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada"));
    }

    private ApplicationException conflict(String message) {
        return new BusinessConflictException(message);
    }

    private String reason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new InvalidRequestException("Debe indicar un motivo de hasta 500 caracteres");
        }
        return reason.trim();
    }

    public ShippingRateDTO getShippingRate() {
        return new ShippingRateDTO(shipping.getFlatRate());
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
            throw conflict("El seguimiento requiere una orden fisica pagada, confirmada o enviada");
        }
        String motive = reason(request.getReason());
        OrderShipmentTracking previous = order.getShipmentTracking();
        String oldCarrier = previous == null ? null : previous.getCarrier();
        String oldNumber = previous == null ? null : previous.getTrackingNumber();
        String oldUrl = previous == null ? null : previous.getTrackingUrl();
        shipping.updateTracking(order, request);
        OrderShipmentTracking next = order.getShipmentTracking();
        if (!Objects.equals(oldCarrier, next.getCarrier()))
            audit(order, actor, "SHIPMENT_CARRIER", oldCarrier, next.getCarrier(), motive);
        if (!Objects.equals(oldNumber, next.getTrackingNumber()))
            audit(order, actor, "SHIPMENT_NUMBER", oldNumber, next.getTrackingNumber(), motive);
        if (!Objects.equals(oldUrl, next.getTrackingUrl()))
            audit(order, actor, "SHIPMENT_URL", oldUrl, next.getTrackingUrl(), motive);
    }

    public Page<OrderListDTO> getMyOrders(
            String email, OrderStatus status, PaymentStatus payment, Pageable pageable) {
        return workflow.search(user(email).getId(), null, status, payment, null, null, pageable)
                .map(order -> {
                    var dto = mapper.map(order, OrderListDTO.class);
                    dto.setShipmentReturned(shipmentReturned(order));
                    return dto;
                });
    }

    public OrderDetailDTO getMyOrder(String email, Long id) {
        return detail(owned(email, id));
    }

    public Page<OrderAdminListDTO> getAdminOrders(
            String email,
            OrderStatus status,
            PaymentStatus payment,
            LocalDateTime start,
            LocalDateTime end,
            Pageable pageable) {
        return workflow.search(null, email, status, payment, start, end, pageable)
                .map(this::adminList);
    }

    public Page<OrderAdminListDTO> getOperationalOrderQueue(
            String email, Pageable pageable) {
        UserModel actor = user(email);
        boolean includePaymentReview =
                actor.getRoleNames().contains("ADMIN") || actor.getRoleNames().contains("SUPPORT");
        return workflow.getOperationalQueue(includePaymentReview, pageable)
                .map(this::adminList);
    }

    public OrderAdminDetailDTO getAdminOrder(Long id) {
        Order order =
                orderDao.getOrderById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada"));
        var dto = mapper.map(order, OrderAdminDetailDTO.class);
        dto.setShipmentReturned(shipmentReturned(order));
        return dto;
    }

    private OrderDetailDTO detail(Order order) {
        var dto = mapper.map(order, OrderDetailDTO.class);
        dto.setShipmentReturned(shipmentReturned(order));
        return dto;
    }

    private OrderAdminListDTO adminList(Order order) {
        var dto = mapper.map(order, OrderAdminListDTO.class);
        dto.setShipmentReturned(shipmentReturned(order));
        return dto;
    }

    private boolean shipmentReturned(Order order) {
        if (order.getDeliveryMethod() != DeliveryMethod.SHIPPING
                || !Set.of(OrderStatus.SHIPPED, OrderStatus.DELIVERED).contains(order.getOrderStatus()))
            return false;
        var receipt = physicalReturns.getByOrderId(order.getIdOrder()).orElse(null);
        if (receipt == null || receipt.getStatus() != PhysicalReturnStatus.RECEIVED) return false;
        var physical = order.getItemsOrder().stream()
                .filter(item -> item.getProductOrderItem() instanceof ProductPhysical)
                .filter(item -> item.getFulfillmentQuantity() > 0)
                .toList();
        boolean mixed = order.getItemsOrder().stream()
                .anyMatch(item -> item.getProductOrderItem() instanceof ProductDigital
                        && item.getFulfillmentQuantity() > 0);
        return mixed && !physical.isEmpty() && physical.stream().allMatch(item ->
                receipt.getItems().stream().anyMatch(line ->
                        Objects.equals(line.getOrderItemId(), item.getIdOrderItem())
                                && line.getReceivedQuantity() >= item.getFulfillmentQuantity()));
    }

    private void audit(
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
                        .anyMatch(item -> item.getProductCartItem() instanceof ProductPhysical);
        shipping.prepare(order, request, requiresShipping);
        order.setDeliveryMethod(
                requiresShipping ? DeliveryMethod.SHIPPING : DeliveryMethod.DIGITAL_DOWNLOAD);
        order.setUserOrder(buyer);
        order.setPurchaseDateOrder(LocalDateTime.now());
        order.setExpiresAt(order.getPurchaseDateOrder().plusMinutes(reservationMinutes));
        order.setOrderStatus(OrderStatus.PENDING);
        order.setPaymentStatus(PaymentStatus.PENDING);
        List<OrderItem> purchased = new ArrayList<>();
        Set<Long> digitalProducts = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        List<CartItem> sorted =
                cart.getItemsCart().stream()
                        .sorted(
                                Comparator.comparing(
                                        item -> item.getProductCartItem().getIdProduct()))
                        .toList();
        for (CartItem item : sorted) {
            int amount = item.getAmountCartItem();
            Product product = workflow.lockProduct(item.getProductCartItem().getIdProduct());
            if (product instanceof ProductDigital
                    && (amount != 1 || !digitalProducts.add(product.getIdProduct()))) {
                throw conflict("Solo se permite una unidad por producto digital");
            }
            if (amount <= 0 || !product.isActive())
                throw conflict("Producto o cantidad no disponible");
            if (product instanceof ProductPhysical physical) {
                if (physical.getStockProduct() < amount)
                    throw new InsufficientStockException("Stock insuficiente");
                physical.setStockProduct(physical.getStockProduct() - amount);
            }
            OrderItem line = new OrderItem(order, product, amount, product.getPriceProduct());
            line.setProductName(product.getNameProduct());
            if (product instanceof ProductDigital digital) {
                if (digital.getDownloadLink() == null || digital.getDownloadLink().isBlank()) {
                    throw conflict("El producto digital no tiene contenido disponible");
                }
                line.setDigitalDownloadLink(digital.getDownloadLink());
            }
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
        audit(order, buyer, "CREATE", null, "PENDING", "Compra desde el carrito");
        return detail(order);
    }

    @Transactional
    public void cancelMyOrder(String email, Long id, String reason) {
        String motive = reason(reason);
        UserModel actor = user(email);
        // Check ownership before locking or revealing the order state.
        owned(email, id);
        Order order = workflow.lockOrder(id);
        if (order.getUserOrder() == null || order.getUserOrder().getId() != actor.getId()) {
            throw new ResourceNotFoundException("Orden no encontrada");
        }
        if (order.getOrderStatus() == OrderStatus.CANCELED) return;
        if (order.getOrderStatus() != OrderStatus.PENDING
                || (order.getPaymentStatus() != PaymentStatus.PENDING
                        && order.getPaymentStatus() != PaymentStatus.FAILED)) {
            throw conflict("Esta orden no admite cancelacion por el cliente");
        }
        cancel(order, actor, motive);
    }

    @Transactional
    public void cancelAdminOrder(String email, Long id, String reason) {
        UserModel actor = user(email);
        Order order = workflow.lockOrder(id);
        cancel(order, actor, reason(reason));
    }

    private void cancel(Order order, UserModel actor, String reason) {
        if (order.getOrderStatus() == OrderStatus.CANCELED) return;
        if (order.getPaymentStatus() == PaymentStatus.REVIEW) {
            throw conflict("No se puede cancelar una orden con el pago en revision");
        }
        if ((order.getOrderStatus() != OrderStatus.PENDING
                        && order.getOrderStatus() != OrderStatus.CONFIRMED)
                || order.getPaymentStatus() == PaymentStatus.PAID
                || order.getPaymentStatus() == PaymentStatus.PARTIALLY_REFUNDED) {
            throw conflict(
                    "La cancelacion requiere una orden sin enviar y sin pago pendiente de"
                            + " reembolso");
        }
        restoreStock(order);
        String before = order.getOrderStatus().name();
        order.setOrderStatus(OrderStatus.CANCELED);
        audit(order, actor, "CANCEL", before, "CANCELED", reason);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelRefundedOrder(Order order) {
        // The provider confirmation already holds this order's write lock.
        if (order.getPaymentStatus() == PaymentStatus.REFUNDED
                && (order.getOrderStatus() == OrderStatus.PENDING
                        || order.getOrderStatus() == OrderStatus.CONFIRMED)) {
            cancel(
                    order,
                    null,
                    order.getSalesChannel() == SalesChannel.IN_STORE
                            ? "Cancelacion por reembolso total presencial registrado"
                            : "Cancelacion por reembolso total verificado del proveedor");
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void cancelChargebackOrder(Order order) {
        if (order.getOrderStatus() != OrderStatus.PENDING
                && order.getOrderStatus() != OrderStatus.CONFIRMED) return;
        restoreStock(order);
        String before = order.getOrderStatus().name();
        order.setOrderStatus(OrderStatus.CANCELED);
        order.getItemsOrder().forEach(item -> item.setCanceledQuantity(item.getAmountOrderItem()));
        audit(
                order,
                null,
                "CHARGEBACK_FULFILLMENT_CANCELED",
                before,
                "CANCELED",
                "Entrega cancelada por contracargo verificado; el caso financiero sigue separado");
    }

    private void restoreStock(Order order) {
        for (OrderItem item :
                (order.isStockDeducted() ? order.getItemsOrder() : List.<OrderItem>of())
                        .stream()
                                .sorted(
                                        Comparator.comparing(
                                                line -> line.getProductOrderItem().getIdProduct()))
                                .toList()) {
            Product product = workflow.lockProduct(item.getProductOrderItem().getIdProduct());
            if (product instanceof ProductPhysical physical) {
                long stock = (long) physical.getStockProduct() + item.getFulfillmentQuantity();
                if (stock > Integer.MAX_VALUE) throw conflict("Stock fuera del limite admitido");
                physical.setStockProduct((int) stock);
            }
        }
        order.setStockDeducted(false);
    }

    @Transactional
    public void updateOrderStatus(String email, Long id, OrderStatus status, String reason) {
        String motive = reason(reason);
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
        if (status == OrderStatus.CANCELED) {
            cancel(order, actor, motive);
            return;
        }
        OrderStatus previous = order.getOrderStatus();
        if (previous == status) return;
        boolean digitalOnly =
                order.getItemsOrder().stream()
                        .filter(item -> item.getFulfillmentQuantity() > 0)
                        .allMatch(item -> item.getProductOrderItem() instanceof ProductDigital);
        boolean allowed =
                (previous == OrderStatus.PENDING && status == OrderStatus.CONFIRMED)
                        || (previous == OrderStatus.CONFIRMED
                                && status == OrderStatus.SHIPPED
                                && order.getDeliveryMethod() == DeliveryMethod.SHIPPING
                                && !digitalOnly)
                        || (previous == OrderStatus.SHIPPED && status == OrderStatus.DELIVERED)
                        || (previous == OrderStatus.CONFIRMED
                                && status == OrderStatus.DELIVERED
                                && (digitalOnly
                                        || order.getDeliveryMethod()
                                                == DeliveryMethod.STORE_PICKUP));
        if (!allowed
                || (order.getPaymentStatus() != PaymentStatus.PAID
                        && order.getPaymentStatus() != PaymentStatus.PARTIALLY_REFUNDED))
            throw conflict("Transicion de orden no permitida");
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
                throw conflict("El retiro no tiene datos de venta presencial");
            order.getStoreSale().setDeliveredAt(LocalDateTime.now());
        }
        order.setOrderStatus(status);
        audit(order, actor, "ORDER_STATUS", previous.name(), status.name(), motive);
    }

    @Transactional
    public void updatePaymentStatus(String email, Long id, PaymentStatus status, String reason) {
        reason(reason);
        if (status == null) throw new InvalidRequestException("Estado requerido");
        user(email);
        workflow.lockOrder(id);
        throw conflict(
                "Los pagos online se verifican con Mercado Pago; las ventas presenciales se"
                        + " registran en /admin/store-sales y sus devoluciones en"
                        + " /admin/store-sales/{orderId}/refund");
    }
}
