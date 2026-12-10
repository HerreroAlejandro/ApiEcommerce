package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.InsufficientStockException;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.models.entity.Cart;
import com.api.crud.models.entity.CartItem;
import com.api.crud.models.entity.Product;
import com.api.crud.repositories.CartItemDao;
import com.api.crud.repositories.ProductLookupDao;

import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class CartItemOperations {
    private final CartItemDao cartItemDao;
    private final ProductLookupDao productDao;

    public CartItemOperations(CartItemDao cartItemDao, ProductLookupDao productDao) {
        this.cartItemDao = cartItemDao;
        this.productDao = productDao;
    }

    static void positive(int amount) {
        if (amount <= 0 || amount > 99999999) {
            throw new InvalidRequestException("La cantidad debe estar entre 1 y 99999999");
        }
    }

    static void available(Product product, long amount) {
        ProductPurchaseRules.requireAllowedQuantity(product, amount);
        if (!product.isActive()) {
            throw new BusinessConflictException("Producto desactivado");
        }
        if (amount > 99999999 || !product.hasStockFor(amount)) {
            throw new InsufficientStockException("Cantidad no disponible");
        }
    }

    void add(Cart cart, Long productId, int amount) {
        Product product =
                productDao
                        .getProductById(productId)
                        .orElseThrow(() -> new ResourceNotFoundException("Producto no encontrado"));
        Optional<CartItem> existingCartItem =
                cartItemDao.getByCartAndProductId(cart.getIdCart(), productId);
        long resultingAmount =
                (long) amount + existingCartItem.map(CartItem::getAmountCartItem).orElse(0);
        available(product, resultingAmount);
        if (existingCartItem.isPresent()) {
            CartItem cartItem = existingCartItem.get();
            cartItem.setAmountCartItem(cartItem.getAmountCartItem() + amount);
            cartItemDao.saveCartItem(cartItem);
        } else {
            CartItem newCartItem = new CartItem();
            newCartItem.setCart(cart);
            newCartItem.setProductCartItem(product);
            newCartItem.setAmountCartItem(amount);
            cartItemDao.saveCartItem(newCartItem);
        }
    }

    void setAmount(CartItem item, int amount) {
        if (amount == 0) {
            item.getCart().getItemsCart().remove(item);
            cartItemDao.removeCartItem(item.getIdCartItem());
        } else {
            item.setAmountCartItem(amount);
        }
    }
}
