package com.api.crud.repositories.impl;

import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.OrderWorkflowDao;

import jakarta.persistence.*;

import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.*;

@Repository
public class OrderWorkflowDaoImp implements OrderWorkflowDao {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void lockUser(Long id) {
        if (entityManager.find(UserModel.class, id, LockModeType.PESSIMISTIC_WRITE) == null) {
            throw new ResourceNotFoundException("Usuario no encontrado");
        }
    }

    @Override
    public long getActivePendingOrderCount(
            Long userId, LocalDateTime now, LocalDateTime legacyCutoff) {
        return entityManager
                .createQuery(
                        "SELECT COUNT(o) FROM Order o WHERE o.userOrder.id = :userId"
                                + " AND o.salesChannel = :channel AND o.orderStatus = :status"
                                + " AND o.paymentStatus IN :payments AND o.stockDeducted = true"
                                + " AND (o.expiresAt > :now OR (o.expiresAt IS NULL"
                                + " AND o.purchaseDateOrder > :legacyCutoff))",
                        Long.class)
                .setParameter("userId", userId)
                .setParameter("channel", SalesChannel.ONLINE)
                .setParameter("status", OrderStatus.PENDING)
                .setParameter("payments", List.of(PaymentStatus.PENDING, PaymentStatus.FAILED))
                .setParameter("now", now)
                .setParameter("legacyCutoff", legacyCutoff)
                .getSingleResult();
    }

    @Override
    public Optional<Cart> lockCart(Long userId) {
        List<Cart> carts =
                entityManager
                        .createQuery(
                                "SELECT DISTINCT c FROM Cart c LEFT JOIN FETCH c.itemsCart WHERE"
                                        + " c.userCart.id = :userId",
                                Cart.class)
                        .setParameter("userId", userId)
                        .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                        .getResultList();
        return carts.stream().findFirst();
    }

    @Override
    public Order lockOrder(Long id) {
        Order order = entityManager.find(Order.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (order == null) throw new ResourceNotFoundException("Orden no encontrada");
        entityManager.refresh(order, LockModeType.PESSIMISTIC_WRITE);
        return order;
    }

    @Override
    public void saveAudit(OrderChangeAudit audit) {
        entityManager.persist(audit);
    }

    @Override
    public void flush() {
        entityManager.flush();
    }

    @Override
    public List<Long> getExpiredOrderIds(
            LocalDateTime now, LocalDateTime legacyCutoff, long afterId, int limit) {
        return entityManager
                .createQuery(
                        "SELECT o.idOrder FROM Order o WHERE o.idOrder > :afterId"
                                + " AND o.orderStatus = :status AND o.paymentStatus IN :payments"
                                + " AND (o.expiresAt <= :now OR (o.expiresAt IS NULL"
                                + " AND o.purchaseDateOrder <= :legacyCutoff)) ORDER BY o.idOrder",
                        Long.class)
                .setParameter("afterId", afterId)
                .setParameter("status", OrderStatus.PENDING)
                .setParameter("payments", List.of(PaymentStatus.PENDING, PaymentStatus.FAILED))
                .setParameter("now", now)
                .setParameter("legacyCutoff", legacyCutoff)
                .setMaxResults(limit)
                .getResultList();
    }
}
