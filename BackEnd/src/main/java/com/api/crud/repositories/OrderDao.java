package com.api.crud.repositories;

import com.api.crud.models.entity.Order;

public interface OrderDao {
    void saveOrder(Order order);
}
