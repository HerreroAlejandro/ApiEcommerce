package com.api.crud.repositories.impl;

import com.api.crud.models.entity.Order;
import com.api.crud.repositories.OrderDao;
import com.api.crud.repositories.OrderLookupDao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@Transactional
public class OrderDaoImp implements OrderDao, OrderLookupDao {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void saveOrder(Order order) {
        if (order.getIdOrder() == null) {
            entityManager.persist(order);
        } else {
            entityManager.merge(order);
        }
    }

    @Override
    public Optional<Order> getOrderById(Long idOrder) {
        return Optional.ofNullable(entityManager.find(Order.class, idOrder));
    }
}
