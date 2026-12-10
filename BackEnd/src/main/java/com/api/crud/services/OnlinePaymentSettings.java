package com.api.crud.services;

public interface OnlinePaymentSettings {

    void requireEnabled();

    String getCollectorId();

    String getCurrency();

    boolean isLiveMode();
}
