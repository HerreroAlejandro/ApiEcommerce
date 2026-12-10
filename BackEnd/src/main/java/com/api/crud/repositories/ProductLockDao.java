package com.api.crud.repositories;

import com.api.crud.models.entity.Product;

public interface ProductLockDao {

    Product lockProduct(Long id);
}
