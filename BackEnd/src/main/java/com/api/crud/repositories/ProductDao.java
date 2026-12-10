package com.api.crud.repositories;

import com.api.crud.models.entity.Product;
import com.api.crud.models.enums.ProductType;

import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;

public interface ProductDao extends ProductLookupDao {

    void saveProduct(Product product);

    List<Product> adminShowProducts(
            String name,
            String category,
            ProductType type,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean active,
            Boolean inStock,
            Pageable pageable);

    long countAdminProducts(
            String name,
            String category,
            ProductType type,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean active,
            Boolean inStock);

    boolean hasProductReferences(Long idProduct);

    boolean deleteProduct(Long idProduct);
}
