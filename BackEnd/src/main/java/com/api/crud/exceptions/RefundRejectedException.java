package com.api.crud.exceptions;

// Internal provider result. It is persisted only after a canonical verification.
public class RefundRejectedException extends ExternalServiceException {

    private final String providerCode;
    private final String description;

    public RefundRejectedException(String providerCode, String description) {
        super("Mercado Pago rechazo la solicitud de reembolso");
        this.providerCode = providerCode;
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public String getProviderCode() {
        return providerCode;
    }
}
