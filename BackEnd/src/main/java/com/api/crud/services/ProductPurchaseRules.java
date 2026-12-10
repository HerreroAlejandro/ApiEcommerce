package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.Product;

final class ProductPurchaseRules {

    private ProductPurchaseRules() {}

    static boolean allowsQuantity(Product product, long quantity) {
        return product.allowsMultipleUnitsPerPurchase() || quantity == 1;
    }

    static void requireAllowedQuantity(Product product, long quantity) {
        if (!allowsQuantity(product, quantity)) {
            throw new BusinessConflictException("Solo se permite una unidad de este producto por compra");
        }
    }
}
