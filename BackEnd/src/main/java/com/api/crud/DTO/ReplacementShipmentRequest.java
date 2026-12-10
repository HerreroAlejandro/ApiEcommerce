package com.api.crud.DTO;

import com.api.crud.validation.HttpUrl;
import jakarta.validation.constraints.*;
import java.util.UUID;

public record ReplacementShipmentRequest(
        @NotNull UUID reference,
        @NotNull @Positive Long orderItemId,
        @NotNull @Positive Integer quantity,
        @NotBlank @Size(max = 60) String carrier,
        @NotBlank @Size(max = 80) String trackingNumber,
        @HttpUrl(allowBlank = true) @Size(max = 200) String trackingUrl,
        @NotBlank @Size(max = 500) String reason) {}
