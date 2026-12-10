package com.api.crud.services;

import com.api.crud.DTO.ProductSaveDTO;
import com.api.crud.models.entity.Product;
import com.api.crud.models.enums.ProductType;

public interface ProductCreation {
    ProductType type();

    Product create(ProductSaveDTO request);
}
