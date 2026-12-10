package com.api.crud.repositories;

import com.api.crud.models.entity.Order;

import java.util.Optional;

public interface OrderLookupDao {
    Optional<Order> getOrderById(Long idOrder);
}
