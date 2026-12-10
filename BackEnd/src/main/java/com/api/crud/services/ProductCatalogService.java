package com.api.crud.services;

import com.api.crud.DTO.ProductCatalogDTO;
import com.api.crud.DTO.ProductDetailDTO;
import com.api.crud.models.entity.Product;
import com.api.crud.models.enums.ProductType;
import com.api.crud.repositories.ProductCatalogDao;
import com.api.crud.validation.InputRules;

import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ProductCatalogService {

    private static final Logger logger = LoggerFactory.getLogger(ProductCatalogService.class);

    private final ProductCatalogDao productDao;
    private final ModelMapper modelMapper;

    public ProductCatalogService(
            ProductCatalogDao productDao,
            ModelMapper modelMapper) {
        this.productDao = productDao;
        this.modelMapper = modelMapper;
    }

    public Page<ProductCatalogDTO> showProducts(
            String name,
            String category,
            ProductType type,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            Pageable pageable) {
        logger.info(
                "Starting to process showProducts in service - name: {}, category: {}, type: {}, minPrice: {}, maxPrice: {}, inStock: {}, page: {}, size: {}",
                name,
                category,
                type,
                minPrice,
                maxPrice,
                inStock,
                pageable.getPageNumber(),
                pageable.getPageSize());
        InputRules.priceRange(minPrice, maxPrice);
        InputRules.page(pageable);
        List<Product> products =
                productDao.showProducts(
                        name, category, type, minPrice, maxPrice, inStock, pageable);
        long totalProducts =
                productDao.countProducts(name, category, type, minPrice, maxPrice, inStock);
        List<ProductCatalogDTO> catalogProducts =
                products.stream()
                        .map(product -> modelMapper.map(product, ProductCatalogDTO.class))
                        .collect(Collectors.toList());
        return new PageImpl<>(catalogProducts, pageable, totalProducts);
    }

    public Optional<ProductDetailDTO> getProductDetailById(Long idProduct) {
        return productDao
                .getProductById(idProduct)
                .filter(Product::isActive)
                .map(product -> modelMapper.map(product, ProductDetailDTO.class));
    }
}
