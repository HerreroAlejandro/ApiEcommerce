package com.api.crud.DTO;

import com.api.crud.models.enums.ReplacementShipmentStatus;
import java.time.LocalDateTime;

public record ReplacementShipmentResponse(
        Long id, Long orderItemId, String productName, int quantity,
        ReplacementShipmentStatus status, String carrier, String trackingNumber,
        String trackingUrl, LocalDateTime shippedAt, LocalDateTime deliveredAt) {}
