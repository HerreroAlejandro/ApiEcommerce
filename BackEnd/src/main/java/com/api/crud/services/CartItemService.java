package com.api.crud.services;

import static com.api.crud.services.CartItemOperations.available;
import static com.api.crud.services.CartItemOperations.positive;

import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.CartItem;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.CartDao;
import com.api.crud.repositories.CartItemDao;
import com.api.crud.repositories.UserDao;

import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

@Service
public class CartItemService {
    private final CartItemDao cartItemDao;
    private final CartDao cartDao;
    private final UserDao userDao;
    private final CartItemOperations operations;

    public CartItemService(
            CartItemDao cartItemDao, CartDao cartDao, UserDao userDao, CartItemOperations operations) {
        this.cartItemDao = cartItemDao;
        this.cartDao = cartDao;
        this.userDao = userDao;
        this.operations = operations;
    }

    private UserModel authenticatedUser(String email) {
        return userDao.getUserByEmail(email).orElseThrow(() -> new UnauthenticatedException());
    }

    private CartItem ownedItem(String email, Long itemId) {
        UserModel user = authenticatedUser(email);
        CartItem item =
                cartItemDao
                        .getCartItemById(itemId)
                        .orElseThrow(() -> new ResourceNotFoundException("Item no encontrado"));
        if (item.getCart().getUserCart().getId() != user.getId() || !item.getCart().isActive()) {
            throw new ResourceNotFoundException("Item no encontrado");
        }
        return item;
    }

    @Transactional
    public void addMyItem(String email, Long productId, int amount) {
        long userId = authenticatedUser(email).getId();
        positive(amount);
        operations.add(cartDao.getOrCreateActiveCart(userId), productId, amount);
    }

    @Transactional
    public void removeMyItem(String email, Long itemId) {
        CartItem item = ownedItem(email, itemId);
        operations.setAmount(item, 0);
    }

    @Transactional
    public void updateMyItemAmount(String email, Long itemId, int amount) {
        positive(amount);
        CartItem item = ownedItem(email, itemId);
        available(item.getProductCartItem(), amount);
        operations.setAmount(item, amount);
    }

    @Transactional
    public void increaseMyItemAmount(String email, Long itemId, int increment) {
        positive(increment);
        CartItem item = ownedItem(email, itemId);
        long amount = (long) item.getAmountCartItem() + increment;
        available(item.getProductCartItem(), amount);
        operations.setAmount(item, (int) amount);
    }

    @Transactional
    public void decreaseMyItemAmount(String email, Long itemId, int decrement) {
        positive(decrement);
        CartItem item = ownedItem(email, itemId);
        operations.setAmount(item, (int) Math.max(0L, (long) item.getAmountCartItem() - decrement));
    }
}
