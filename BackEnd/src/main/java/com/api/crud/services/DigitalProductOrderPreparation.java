package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.OrderItem;
import com.api.crud.models.entity.ProductDigital;
import com.api.crud.models.enums.ProductType;

import org.springframework.stereotype.Component;

@Component
public class DigitalProductOrderPreparation implements ProductOrderPreparation {
    @Override
    public ProductType type() {
        return ProductType.DIGITAL;
    }

    @Override
    public void prepare(OrderItem item) {
        if (!(item.getProductOrderItem() instanceof ProductDigital product)) {
            throw new BusinessConflictException("Producto no disponible para la compra");
        }
        String source = product.getDownloadLink();
        if (source == null || source.isBlank()) {
            throw new BusinessConflictException("El producto digital no tiene contenido disponible");
        }
        item.setDigitalDownloadLink(source);
    }
}
