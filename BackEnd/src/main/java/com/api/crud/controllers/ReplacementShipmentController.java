package com.api.crud.controllers;

import com.api.crud.DTO.ReplacementShipmentRequest;
import com.api.crud.DTO.ReplacementShipmentResponse;
import com.api.crud.models.enums.ReplacementShipmentStatus;
import com.api.crud.services.ReplacementShipmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
public class ReplacementShipmentController {
    private final ReplacementShipmentService replacements;

    public ReplacementShipmentController(ReplacementShipmentService replacements) {
        this.replacements = replacements;
    }

    @GetMapping("/orders/{orderId}/replacement-shipments")
    public List<ReplacementShipmentResponse> getForCustomer(Principal actor, @PathVariable @Positive Long orderId) {
        return replacements.getForCustomer(actor.getName(), orderId);
    }

    @GetMapping("/admin/orders/{orderId}/replacement-shipments")
    public List<ReplacementShipmentResponse> getForStaff(@PathVariable @Positive Long orderId) {
        return replacements.list(orderId);
    }

    @PostMapping("/admin/orders/{orderId}/replacement-shipments")
    @ResponseStatus(HttpStatus.CREATED)
    public ReplacementShipmentResponse create(Principal actor, @PathVariable @Positive Long orderId,
            @Valid @RequestBody ReplacementShipmentRequest request) {
        return replacements.create(actor.getName(), orderId, request);
    }

    @PatchMapping("/admin/orders/{orderId}/replacement-shipments/{id}/{status}")
    public ReplacementShipmentResponse changeStatus(Principal actor, @PathVariable @Positive Long orderId,
            @PathVariable @Positive Long id, @PathVariable ReplacementShipmentStatus status) {
        return replacements.changeStatus(actor.getName(), orderId, id, status);
    }
}
