package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.InsufficientStockException;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.OrderItem;
import com.api.crud.models.entity.Product;
import com.api.crud.models.entity.ProductPhysical;
import com.api.crud.repositories.ProductLockDao;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class InventoryService {

    private final ProductLockDao products;

    public InventoryService(ProductLockDao products) {
        this.products = products;
    }

    public Product lockProduct(Long id) {
        return products.lockProduct(id);
    }

    public boolean hasAvailableStock(ProductPhysical product, long quantity) {
        return quantity > 0 && product.hasStockFor(quantity);
    }

    public void requireAvailableStock(ProductPhysical product, int quantity) {
        if (quantity <= 0) throw new BusinessConflictException("Producto o cantidad no disponible");
        if (!hasAvailableStock(product, quantity))
            throw new InsufficientStockException("Stock insuficiente");
    }

    // The caller locks the product before checking and reserving its stock.
    public void reserveLockedProduct(ProductPhysical product, int quantity) {
        requireAvailableStock(product, quantity);
        product.setStockProduct(product.getStockProduct() - quantity);
    }

    // Lock products in ID order and check the entire reservation before changing stock.
    public void reserveForLatePayment(Order order) {
        Map<Long, Long> physicalQuantities = new TreeMap<>();
        for (OrderItem item : order.getItemsOrder()) {
            if (item.getFulfillmentQuantity() <= 0) continue;
            Product product = item.getProductOrderItem();
            if (product instanceof ProductPhysical) {
                physicalQuantities.merge(
                        product.getIdProduct(), (long) item.getFulfillmentQuantity(), Long::sum);
            }
        }
        Map<Long, ProductPhysical> lockedPhysicalProducts = new TreeMap<>();
        for (Map.Entry<Long, Long> entry : physicalQuantities.entrySet()) {
            Product locked = lockProduct(entry.getKey());
            if (!(locked instanceof ProductPhysical physical)
                    || !hasAvailableStock(physical, entry.getValue())) {
                throw new BusinessConflictException(
                        "No hay stock suficiente para continuar el pedido; resuelve el pago mediante reembolso");
            }
            lockedPhysicalProducts.put(entry.getKey(), physical);
        }
        physicalQuantities.forEach(
                (productId, quantity) -> reserveLockedProduct(
                        lockedPhysicalProducts.get(productId), Math.toIntExact(quantity)));
    }

    // The caller holds the order lock, which also protects the reservation flag.
    public void releaseReservation(Order order) {
        if (!order.isStockDeducted()) return;
        var items = order.getItemsOrder().stream()
                .sorted(Comparator.comparing(item -> item.getProductOrderItem().getIdProduct()))
                .toList();
        for (OrderItem item : items) {
            Product product = lockProduct(item.getProductOrderItem().getIdProduct());
            if (product instanceof ProductPhysical physical) {
                releaseLockedUnits(physical, item.getFulfillmentQuantity());
            }
        }
        order.setStockDeducted(false);
    }

    public void releaseLockedUnits(ProductPhysical product, int quantity) {
        product.setStockProduct(stockAfterIncrease(product, quantity));
    }

    public void restockReceivedProducts(Map<ProductPhysical, Long> receivedQuantities) {
        Map<ProductPhysical, Integer> updatedStocks = new LinkedHashMap<>();
        receivedQuantities.forEach(
                (product, quantity) -> updatedStocks.put(product, stockAfterIncrease(product, quantity)));
        updatedStocks.forEach(ProductPhysical::setStockProduct);
    }

    public void setStock(Product product, int stock) {
        ProductPhysical physical = requirePhysicalProduct(product);
        if (stock < 0) throw new InvalidRequestException("Stock cannot be negative");
        physical.setStockProduct(stock);
    }

    public void adjustStock(Product product, int adjustment) {
        ProductPhysical physical = requirePhysicalProduct(product);
        long stock = (long) physical.getStockProduct() + adjustment;
        if (stock < 0 || stock > Integer.MAX_VALUE) {
            throw new InvalidRequestException("El ajuste produce un stock fuera de rango");
        }
        physical.setStockProduct((int) stock);
    }

    private ProductPhysical requirePhysicalProduct(Product product) {
        if (product instanceof ProductPhysical physical) return physical;
        throw new BusinessConflictException("Los productos digitales no manejan stock");
    }

    private int stockAfterIncrease(ProductPhysical product, long quantity) {
        int current = product.getStockProduct();
        if (quantity < 0 || quantity > (long) Integer.MAX_VALUE - current)
            throw new BusinessConflictException("Stock fuera del limite admitido");
        return (int) (current + quantity);
    }
}
