package com.api.crud.services;

import static com.api.crud.services.CartItemOperations.available;
import static com.api.crud.services.CartItemOperations.positive;

import com.api.crud.DTO.CartItemAdminDetailDTO;
import com.api.crud.DTO.CartItemAdminListDTO;
import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.Cart;
import com.api.crud.models.entity.CartChangeAudit;
import com.api.crud.models.entity.CartItem;
import com.api.crud.models.entity.UserModel;
import com.api.crud.repositories.CartChangeAuditDao;
import com.api.crud.repositories.CartDao;
import com.api.crud.repositories.CartItemDao;
import com.api.crud.repositories.UserDao;

import jakarta.transaction.Transactional;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class AdminCartService {
    private final CartItemDao cartItemDao;
    private final CartDao cartDao;
    private final UserDao userDao;
    private final ModelMapper modelMapper;
    private final CartChangeAuditDao cartChangeAuditDao;
    private final CartItemOperations operations;

    public AdminCartService(
            CartItemDao cartItemDao, CartDao cartDao, UserDao userDao,
            ModelMapper modelMapper, CartChangeAuditDao cartChangeAuditDao,
            CartItemOperations operations) {
        this.cartItemDao = cartItemDao;
        this.cartDao = cartDao;
        this.userDao = userDao;
        this.modelMapper = modelMapper;
        this.cartChangeAuditDao = cartChangeAuditDao;
        this.operations = operations;
    }

    private String validReason(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            throw new InvalidRequestException("Debe indicar un motivo de hasta 500 caracteres");
        }
        return reason.trim();
    }

    private void audit(
            UserModel actor,
            Cart cart,
            Long productId,
            String action,
            int previous,
            int amount,
            String reason) {
        CartChangeAudit record = new CartChangeAudit();
        record.setActorUserId(actor.getId());
        record.setTargetUserId(cart.getUserCart().getId());
        record.setCartId(cart.getIdCart());
        record.setProductId(productId);
        record.setAction(action);
        record.setPreviousAmount(previous);
        record.setNewAmount(amount);
        record.setReason(reason);
        record.setCreatedAt(LocalDateTime.now());
        cartChangeAuditDao.save(record);
    }

    private CartItem adminItem(Long itemId) {
        CartItem item =
                cartItemDao
                        .getCartItemById(itemId)
                        .orElseThrow(() -> new ResourceNotFoundException("Item no encontrado"));
        if (!item.getCart().isActive()) {
            throw new BusinessConflictException("Carrito inactivo");
        }
        return item;
    }

    @Transactional
    public void changeAdminCartState(String email, Long cartId, boolean active, String reason) {
        String motive = validReason(reason);
        UserModel actor = authenticatedUser(email);
        Cart cart =
                cartDao.getCartById(cartId)
                        .orElseThrow(() -> new ResourceNotFoundException("Carrito no encontrado"));
        if (cart.isActive() != active) {
            audit(actor, cart, null, active ? "ENABLE" : "DISABLE", 0, 0, motive);
            cart.setActive(active);
        }
    }

    @Transactional
    public void deleteAdminCart(String email, Long cartId, String reason) {
        String motive = validReason(reason);
        UserModel actor = authenticatedUser(email);
        Cart cart =
                cartDao.getCartById(cartId)
                        .orElseThrow(() -> new ResourceNotFoundException("Carrito no encontrado"));
        for (CartItem item : cart.getItemsCart()) {
            audit(
                    actor,
                    cart,
                    item.getProductCartItem().getIdProduct(),
                    "DELETE_ITEM",
                    item.getAmountCartItem(),
                    0,
                    motive);
        }
        audit(actor, cart, null, "DELETE_CART", 0, 0, motive);
        cartDao.deleteCartById(cartId);
    }

    @Transactional
    public void addAdminItem(String email, Long userId, Long productId, int amount, String reason) {
        String motive = validReason(reason);
        UserModel actor = authenticatedUser(email);
        userDao.getUserById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        positive(amount);
        Cart cart = cartDao.getOrCreateActiveCart(userId);
        int previous =
                cartItemDao
                        .getByCartAndProductId(cart.getIdCart(), productId)
                        .map(CartItem::getAmountCartItem)
                        .orElse(0);
        operations.add(cart, productId, amount);
        audit(actor, cart, productId, "ADD", previous, previous + amount, motive);
    }

    @Transactional
    public void updateAdminItemAmount(String email, Long itemId, int amount, String reason) {
        changeAdminAmount(email, itemId, amount, "SET", reason);
    }

    @Transactional
    public void increaseAdminItemAmount(String email, Long itemId, int amount, String reason) {
        positive(amount);
        changeAdminAmount(email, itemId, amount, "INCREASE", reason);
    }

    @Transactional
    public void decreaseAdminItemAmount(String email, Long itemId, int amount, String reason) {
        positive(amount);
        changeAdminAmount(email, itemId, amount, "DECREASE", reason);
    }

    @Transactional
    public void removeAdminItem(String email, Long itemId, String reason) {
        changeAdminAmount(email, itemId, 0, "REMOVE", reason);
    }

    private void changeAdminAmount(
            String email, Long itemId, int amount, String action, String reason) {
        String motive = validReason(reason);
        UserModel actor = authenticatedUser(email);
        CartItem item = adminItem(itemId);
        int previous = item.getAmountCartItem();
        long next =
                switch (action) {
                    case "INCREASE" -> (long) previous + amount;
                    case "DECREASE" -> Math.max(0L, (long) previous - amount);
                    default -> amount;
                };
        if (!action.equals("REMOVE") && !action.equals("DECREASE")) {
            positive(amount);
            available(item.getProductCartItem(), next);
        }
        audit(
                actor,
                item.getCart(),
                item.getProductCartItem().getIdProduct(),
                action,
                previous,
                (int) next,
                motive);
        operations.setAmount(item, (int) next);
    }

    @Transactional
    public void clearAdminCart(String email, Long cartId, String reason) {
        String motive = validReason(reason);
        UserModel actor = authenticatedUser(email);
        Cart cart =
                cartDao.getCartById(cartId)
                        .orElseThrow(() -> new ResourceNotFoundException("Carrito no encontrado"));
        if (!cart.isActive()) {
            throw new BusinessConflictException("Carrito inactivo");
        }
        if (cart.getItemsCart().isEmpty()) {
            audit(actor, cart, null, "CLEAR", 0, 0, motive);
        }
        for (CartItem item : cart.getItemsCart()) {
            audit(
                    actor,
                    cart,
                    item.getProductCartItem().getIdProduct(),
                    "CLEAR",
                    item.getAmountCartItem(),
                    0,
                    motive);
        }
        cart.getItemsCart().clear();
    }

    private UserModel authenticatedUser(String email) {
        return userDao.getUserByEmail(email).orElseThrow(() -> new UnauthenticatedException());
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public Optional<CartItemAdminDetailDTO> getCartItemById(Long cartItemId) {
        return cartItemDao
                .getCartItemById(cartItemId)
                .map(item -> modelMapper.map(item, CartItemAdminDetailDTO.class));
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public List<CartItemAdminListDTO> getItemsByCartId(Long cartId) {
        cartDao.getCartById(cartId)
                .orElseThrow(() -> new ResourceNotFoundException("Carrito no encontrado"));
        return cartItemDao.getItemsByCartId(cartId).stream()
                .map(item -> modelMapper.map(item, CartItemAdminListDTO.class))
                .toList();
    }
}
