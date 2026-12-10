package com.api.crud.controllers;

import com.api.crud.DTO.*;
import com.api.crud.models.enums.*;
import com.api.crud.services.OrderQueryService;
import com.api.crud.services.OrderService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.data.domain.*;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/orders")
public class OrderController {

    private final OrderService orderService;
    private final OrderQueryService queries;

    public OrderController(OrderService orderService, OrderQueryService queries) {
        this.orderService = orderService;
        this.queries = queries;
    }

    @PostMapping("/createOrder")
    public ResponseEntity<OrderDetailDTO> createOrder(
            Authentication authentication,
            @Valid @RequestBody(required = false) OrderCreateRequestDTO request) {
        OrderDetailDTO dto = orderService.createMyOrder(authentication.getName(), request);
        return ResponseEntity.created(URI.create("/orders/" + dto.getIdOrder())).body(dto);
    }

    @GetMapping("/shipping-rate")
    public ResponseEntity<ShippingRateDTO> getShippingRate() {
        return ResponseEntity.ok(orderService.getShippingRate());
    }

    @GetMapping("/getMyOrders")
    public ResponseEntity<Page<OrderListDTO>> getMyOrders(
            Authentication authentication,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @PageableDefault(size = 10) Pageable pageable) {
        return ResponseEntity.ok(
                queries.getMyOrders(
                        authentication.getName(), status, paymentStatus, pageable));
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<OrderDetailDTO> getOrderById(
            Authentication authentication, @PathVariable @Positive Long orderId) {
        return ResponseEntity.ok(queries.getMyOrder(authentication.getName(), orderId));
    }

    @PatchMapping("/{orderId}/cancel")
    public ResponseEntity<Void> cancelOrder(
            Authentication authentication,
            @PathVariable @Positive Long orderId,
            @Valid @RequestBody ChangeReasonRequestDTO dto) {
        orderService.cancelMyOrder(authentication.getName(), orderId, dto.getReason());
        return ResponseEntity.noContent().build();
    }
}
