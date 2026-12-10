package com.api.crud.repositories;

import com.api.crud.models.entity.Product;

import java.util.Optional;

public interface ProductLookupDao {
    Optional<Product> getProductById(Long idProduct);
}
