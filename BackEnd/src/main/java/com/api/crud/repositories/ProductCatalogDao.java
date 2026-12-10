package com.api.crud.repositories;

import com.api.crud.models.entity.Product;
import com.api.crud.models.enums.ProductType;

import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;

public interface ProductCatalogDao extends ProductLookupDao {

    List<Product> showProducts(
            String name,
            String category,
            ProductType type,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            Pageable pageable);

    long countProducts(
            String name,
            String category,
            ProductType type,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock);
}
