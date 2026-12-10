package com.api.crud.models.entity;

import com.api.crud.models.enums.ProductType;

import jakarta.persistence.*;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "productphysical")
@DiscriminatorValue("PHYSICAL")
public class ProductPhysical extends Product {

    @Column(name = "stockProduct")
    @Getter
    @Setter
    @NotNull(message = "Stock cannot be null")
    @Min(value = 0, message = "Stock cannot be negative")
    private Integer stockProduct;

    public ProductPhysical(
            String nameProduct,
            BigDecimal priceProduct,
            String description,
            String imageUrl,
            String category,
            int stockProduct) {
        super(nameProduct, priceProduct, description, imageUrl, category, ProductType.PHYSICAL);
        this.stockProduct = stockProduct;
    }

    public ProductPhysical() {
        super(ProductType.PHYSICAL);
    }

    @Override
    public boolean requiresShipping() {
        return true;
    }

    @Override
    public boolean hasStockFor(long quantity) {
        return stockProduct != null && stockProduct >= quantity;
    }
}
