package com.api.crud.models.enums;

public enum ProviderPaymentState {
    APPROVED("approved"),
    PENDING("pending"),
    PROCESSING("in_process"),
    AUTHORIZED("authorized"),
    REJECTED("rejected"),
    CANCELLED("cancelled"),
    REFUNDED("refunded"),
    CHARGEBACK("charged_back"),
    REIMBURSED_CHARGEBACK("charged_back"),
    UNKNOWN("unknown");

    private final String storedCode;

    ProviderPaymentState(String storedCode) {
        this.storedCode = storedCode;
    }

    public String storedCode() {
        return storedCode;
    }

    public boolean isPending() {
        return this == PENDING || this == PROCESSING || this == AUTHORIZED;
    }

    public boolean isUnsuccessful() {
        return this == REJECTED || this == CANCELLED;
    }

    public boolean isChargeback() {
        return this == CHARGEBACK || this == REIMBURSED_CHARGEBACK;
    }

    // Existing payments store the normalized code and the provider detail in separate columns.
    public static ProviderPaymentState fromStored(String status, String detail) {
        if (status == null) return UNKNOWN;
        return switch (status) {
            case "approved" -> APPROVED;
            case "pending" -> PENDING;
            case "in_process" -> PROCESSING;
            case "authorized" -> AUTHORIZED;
            case "rejected" -> REJECTED;
            case "cancelled" -> CANCELLED;
            case "refunded" -> REFUNDED;
            case "charged_back" -> "reimbursed".equals(detail) ? REIMBURSED_CHARGEBACK : CHARGEBACK;
            default -> UNKNOWN;
        };
    }
}
