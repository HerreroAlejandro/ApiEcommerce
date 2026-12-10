package com.api.crud.services;

import com.api.crud.models.entity.OrderItem;
import com.api.crud.models.enums.ProductType;

public interface ProductOrderPreparation {
    ProductType type();

    void prepare(OrderItem item);
}
