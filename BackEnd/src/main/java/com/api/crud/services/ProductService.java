package com.api.crud.services;

import com.api.crud.DTO.*;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.Product;
import com.api.crud.models.entity.ProductDigital;
import com.api.crud.models.entity.ProductPhysical;
import com.api.crud.models.enums.ProductType;
import com.api.crud.repositories.ProductCategoryDao;
import com.api.crud.repositories.ProductDao;
import com.api.crud.validation.InputRules;

import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ProductService {

    private static final Logger logger = LoggerFactory.getLogger(ProductService.class);

    @Autowired
    private ProductDao productDao;

    @Autowired
    private ProductCategoryDao productCategoryDao;

    @Autowired
    private ModelMapper modelMapper;

    public void saveProduct(ProductSaveDTO productSaveDTO) {
        String categoryName = resolveActiveCategory(productSaveDTO.getCategory(), null);
        Product product;
        switch (productSaveDTO.getType()) {
            case DIGITAL:
                if (!StringUtils.hasText(productSaveDTO.getDownloadLink())) {
                    throw new InvalidRequestException("Digital product must have a download link");
                }
                if (productSaveDTO.getStockProduct() != null) {
                    throw new InvalidRequestException("Digital product cannot have stock");
                }
                product = modelMapper.map(productSaveDTO, ProductDigital.class);
                break;
            case PHYSICAL:
                if (StringUtils.hasText(productSaveDTO.getDownloadLink())
                        || StringUtils.hasText(productSaveDTO.getLicense())) {
                    throw new InvalidRequestException(
                            "Physical product cannot have digital product fields");
                }
                product = modelMapper.map(productSaveDTO, ProductPhysical.class);
                break;
            default:
                throw new InvalidRequestException(
                        "Invalid product type: " + productSaveDTO.getType());
        }
        product.setCategory(categoryName);
        product.setActive(true);
        productDao.saveProduct(product);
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

    public Page<ProductAdminCatalogDTO> adminShowProducts(
            String name,
            String category,
            ProductType type,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean active,
            Boolean inStock,
            Pageable pageable) {
        logger.info(
                "Starting to process adminShowProducts in service - name: {}, category: {}, type: {}, minPrice: {}, maxPrice: {}, active: {}, inStock: {}, page: {}, size: {}",
                name,
                category,
                type,
                minPrice,
                maxPrice,
                active,
                inStock,
                pageable.getPageNumber(),
                pageable.getPageSize());
        InputRules.priceRange(minPrice, maxPrice);
        InputRules.page(pageable);
        List<Product> products =
                productDao.adminShowProducts(
                        name, category, type, minPrice, maxPrice, active, inStock, pageable);
        long totalProducts =
                productDao.countAdminProducts(
                        name, category, type, minPrice, maxPrice, active, inStock);
        List<ProductAdminCatalogDTO> adminProducts =
                products.stream()
                        .map(product -> modelMapper.map(product, ProductAdminCatalogDTO.class))
                        .collect(Collectors.toList());
        return new PageImpl<>(adminProducts, pageable, totalProducts);
    }

    public Optional<ProductDetailDTO> getProductDetailById(Long idProduct) {
        return productDao
                .getProductById(idProduct)
                .filter(Product::isActive)
                .map(product -> modelMapper.map(product, ProductDetailDTO.class));
    }

    public Optional<ProductAdminDetailDTO> getProductAdminDetailById(Long idProduct) {
        return productDao
                .getProductById(idProduct)
                .map(product -> modelMapper.map(product, ProductAdminDetailDTO.class));
    }

    @Transactional
    public boolean deleteProduct(Long idProduct) {
        logger.info("Starting to process delete Product with id {} in services", idProduct);
        if (productDao.getProductById(idProduct).isEmpty()) {
            return false;
        }
        if (productDao.hasProductReferences(idProduct)) {
            throw new BusinessConflictException(
                    "El producto tiene registros asociados y no puede eliminarse. Puede desactivarlo");
        }
        boolean result;
        try {
            result = productDao.deleteProduct(idProduct);
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessConflictException(
                    "El producto tiene registros asociados y no puede eliminarse. Puede desactivarlo");
        }
        if (result) {
            logger.info("Product with id {} deleted", idProduct);
        } else {
            logger.debug("Product with id {} not deleted in services", idProduct);
        }
        return result;
    }

    @Transactional
    public boolean updateProductStock(Long idProduct, ProductStockUpdateDTO stockDTO) {
        logger.info("Updating stock for product ID {} in service", idProduct);
        Optional<Product> product = productDao.getProductById(idProduct);
        if (product.isEmpty()) {
            return false;
        }
        if (!(product.get() instanceof ProductPhysical)) {
            throw new BusinessConflictException("Los productos digitales no manejan stock");
        }
        ProductPhysical physicalProduct = (ProductPhysical) product.get();
        physicalProduct.setStockProduct(stockDTO.getNewStockProduct());
        return true;
    }

    @Transactional
    public boolean updateProductPrice(Long idProduct, ProductPriceUpdateDTO priceDTO) {
        logger.info("Updating price for product ID {} in service", idProduct);
        Optional<Product> product = productDao.getProductById(idProduct);
        if (product.isEmpty()) {
            return false;
        }
        product.get().setPriceProduct(priceDTO.getNewPriceProduct());
        return true;
    }

    @Transactional
    public boolean adjustProductPrice(Long idProduct, ProductPriceAdjustmentDTO adjustmentDTO) {
        logger.info(
                "Adjusting price for product ID {} by {}%",
                idProduct, adjustmentDTO.getPercentage());
        boolean updated = false;
        Optional<Product> productOpt = productDao.getProductById(idProduct);
        if (productOpt.isPresent()) {
            Product product = productOpt.get();
            BigDecimal currentPrice = product.getPriceProduct();
            BigDecimal percentage = adjustmentDTO.getPercentage();
            BigDecimal adjustment =
                    currentPrice.multiply(percentage).divide(BigDecimal.valueOf(100));
            BigDecimal newPrice = currentPrice.add(adjustment).setScale(2, RoundingMode.HALF_UP);
            InputRules.price(newPrice);
            product.setPriceProduct(newPrice);
            updated = true;
        }
        return updated;
    }

    @Transactional
    public boolean adjustProductStock(Long idProduct, ProductStockAdjustmentDTO adjustmentDTO) {
        logger.info(
                "Adjusting stock for product ID {} by {} units",
                idProduct,
                adjustmentDTO.getAdjustment());
        boolean updated = false;
        Optional<Product> productOpt = productDao.getProductById(idProduct);
        if (productOpt.isPresent()) {
            Product product = productOpt.get();
            if (product instanceof ProductPhysical physicalProduct) {
                int currentStock = physicalProduct.getStockProduct();
                int adjustment = adjustmentDTO.getAdjustment();
                long newStock = (long) currentStock + adjustment;
                if (newStock < 0 || newStock > Integer.MAX_VALUE) {
                    throw new InvalidRequestException("El ajuste produce un stock fuera de rango");
                }
                if (newStock >= 0) {
                    physicalProduct.setStockProduct((int) newStock);
                    updated = true;
                }
            } else {
                throw new BusinessConflictException("Los productos digitales no manejan stock");
            }
        }
        return updated;
    }

    @Transactional
    public boolean disableProduct(Long idProduct) {
        logger.info("Disabling product with id {}", idProduct);
        boolean success = false;
        Optional<Product> productOpt = productDao.getProductById(idProduct);
        if (productOpt.isPresent()) {
            Product product = productOpt.get();
            product.setActive(false);
            success = true;
        }
        return success;
    }

    @Transactional
    public boolean enableProduct(Long idProduct) {
        logger.info("Enabling product with id {}", idProduct);
        boolean success = false;
        Optional<Product> productOpt = productDao.getProductById(idProduct);
        if (productOpt.isPresent()) {
            Product product = productOpt.get();
            product.setActive(true);
            success = true;
        }
        return success;
    }

    @Transactional
    public boolean updateProductInfo(Long idProduct, ProductUpdateDTO productDTO) {
        logger.info("Updating product information for product ID {}", idProduct);
        boolean updated = false;
        Optional<Product> productOpt = productDao.getProductById(idProduct);
        if (productOpt.isPresent()) {
            Product product = productOpt.get();
            boolean hasChanges =
                    productDTO.getNameProduct() != null
                            || productDTO.getDescription() != null
                            || productDTO.getCategory() != null
                            || productDTO.getImageUrl() != null
                            || productDTO.getDownloadLink() != null
                            || productDTO.getLicense() != null;
            if (!hasChanges) {
                throw new InvalidRequestException(
                        "At least one product attribute must be provided");
            }
            boolean hasDigitalFields =
                    productDTO.getDownloadLink() != null || productDTO.getLicense() != null;
            if (hasDigitalFields && !(product instanceof ProductDigital)) {
                throw new InvalidRequestException(
                        "Physical product cannot have digital product fields");
            }
            if (productDTO.getNameProduct() != null) {
                product.setNameProduct(productDTO.getNameProduct());
            }
            if (productDTO.getDescription() != null) {
                product.setDescription(productDTO.getDescription());
            }
            if (productDTO.getCategory() != null) {
                product.setCategory(
                        resolveActiveCategory(productDTO.getCategory(), product.getCategory()));
            }
            if (productDTO.getImageUrl() != null) {
                product.setImageUrl(productDTO.getImageUrl());
            }
            if (product instanceof ProductDigital digitalProduct) {
                if (productDTO.getDownloadLink() != null) {
                    digitalProduct.setDownloadLink(productDTO.getDownloadLink());
                }
                if (productDTO.getLicense() != null) {
                    digitalProduct.setLicense(productDTO.getLicense());
                }
            }
            updated = true;
        }
        return updated;
    }

    private String resolveActiveCategory(String requestedName, String currentName) {
        if (!StringUtils.hasText(requestedName)) {
            throw new InvalidRequestException("Debe seleccionar una categoria valida");
        }
        String name = requestedName.trim();
        var category =
                productCategoryDao
                        .getByName(name)
                        .orElseThrow(
                                () ->
                                        new InvalidRequestException(
                                                "La categoria seleccionada no existe"));
        if (!category.isActive()
                && !category
                        .getName()
                        .equalsIgnoreCase(currentName == null ? "" : currentName)) {
            throw new InvalidRequestException("La categoria seleccionada esta desactivada");
        }
        return category.getName();
    }
}
