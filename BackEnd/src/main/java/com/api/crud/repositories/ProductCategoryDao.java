package com.api.crud.repositories;

import com.api.crud.models.entity.ProductCategory;

import java.util.List;
import java.util.Optional;

public interface ProductCategoryDao {

    List<ProductCategory> getActiveCategories();

    List<ProductCategory> getAllCategories();

    Optional<ProductCategory> getById(Long id);

    Optional<ProductCategory> getByName(String name);

    long countProductReferences(String name);

    void save(ProductCategory category);
}
