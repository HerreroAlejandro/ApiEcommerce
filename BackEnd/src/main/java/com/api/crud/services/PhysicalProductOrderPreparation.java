package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.OrderItem;
import com.api.crud.models.entity.ProductPhysical;
import com.api.crud.models.enums.ProductType;

import org.springframework.stereotype.Component;

@Component
public class PhysicalProductOrderPreparation implements ProductOrderPreparation {
    private final InventoryService inventory;

    public PhysicalProductOrderPreparation(InventoryService inventory) {
        this.inventory = inventory;
    }

    @Override
    public ProductType type() {
        return ProductType.PHYSICAL;
    }

    @Override
    public void prepare(OrderItem item) {
        if (!(item.getProductOrderItem() instanceof ProductPhysical product)) {
            throw new BusinessConflictException("Producto no disponible para la compra");
        }
        inventory.reserveLockedProduct(product, item.getAmountOrderItem());
    }
}
