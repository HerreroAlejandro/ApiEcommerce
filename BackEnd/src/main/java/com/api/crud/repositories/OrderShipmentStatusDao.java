package com.api.crud.repositories;

public interface OrderShipmentStatusDao {

    boolean isShipmentReturned(Long orderId);
}
