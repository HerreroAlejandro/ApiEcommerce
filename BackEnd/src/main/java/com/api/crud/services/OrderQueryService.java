package com.api.crud.services;

import com.api.crud.DTO.OrderAdminDetailDTO;
import com.api.crud.DTO.OrderAdminListDTO;
import com.api.crud.DTO.OrderDetailDTO;
import com.api.crud.DTO.OrderListDTO;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.UserModel;
import com.api.crud.models.enums.OrderStatus;
import com.api.crud.models.enums.PaymentStatus;
import com.api.crud.repositories.OrderLookupDao;
import com.api.crud.repositories.OrderQueryDao;
import com.api.crud.repositories.OrderShipmentStatusDao;
import com.api.crud.repositories.PaymentDao;
import com.api.crud.repositories.UserDao;

import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;

@Service
@Transactional(readOnly = true)
public class OrderQueryService {

    private final OrderLookupDao orderDao;
    private final UserDao userDao;
    private final OrderQueryDao queries;
    private final OrderShipmentStatusDao shipments;
    private final PaymentDao payments;
    private final ModelMapper mapper;

    public OrderQueryService(
            OrderLookupDao orderDao,
            UserDao userDao,
            OrderQueryDao queries,
            OrderShipmentStatusDao shipments,
            PaymentDao payments,
            ModelMapper mapper) {
        this.orderDao = orderDao;
        this.userDao = userDao;
        this.queries = queries;
        this.shipments = shipments;
        this.payments = payments;
        this.mapper = mapper;
    }

    public Page<OrderListDTO> getMyOrders(
            String email, OrderStatus status, PaymentStatus payment, Pageable pageable) {
        return queries.search(user(email).getId(), null, status, payment, null, null, pageable)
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
        return queries.search(null, email, status, payment, start, end, pageable)
                .map(this::adminList);
    }

    public Page<OrderAdminListDTO> getOperationalOrderQueue(
            String email, Pageable pageable) {
        UserModel actor = user(email);
        boolean includePaymentReview =
                actor.getRoleNames().contains("ADMIN") || actor.getRoleNames().contains("SUPPORT");
        return queries.getOperationalQueue(includePaymentReview, pageable)
                .map(this::adminList);
    }

    public OrderAdminDetailDTO getAdminOrder(Long id) {
        Order order =
                orderDao.getOrderById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada"));
        var dto = mapper.map(order, OrderAdminDetailDTO.class);
        dto.setShipmentReturned(shipmentReturned(order));
        dto.setPaymentVerificationAvailable(
                Set.of(PaymentStatus.PENDING, PaymentStatus.FAILED, PaymentStatus.REVIEW)
                        .contains(order.getPaymentStatus())
                        && payments.getCheckoutByOrderId(id)
                                .map(checkout -> checkout.getProviderOrderId())
                                .filter(providerId -> !providerId.isBlank())
                                .isPresent());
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
        return OrderTransitions.wasDispatchedForShipping(order)
                && shipments.isShipmentReturned(order.getIdOrder());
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
}
