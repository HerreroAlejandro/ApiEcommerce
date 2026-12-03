package com.api.crud.repositories.impl;

import com.api.crud.models.entity.ProductCategory;
import com.api.crud.repositories.ProductCategoryDao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.NoResultException;
import jakarta.persistence.PersistenceContext;
import jakarta.transaction.Transactional;

import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@Transactional
public class ProductCategoryDaoImp implements ProductCategoryDao {

    @PersistenceContext private EntityManager entityManager;

    @Override
    public List<ProductCategory> getActiveCategories() {
        return entityManager
                .createQuery(
                        "SELECT c FROM ProductCategory c WHERE c.active = true ORDER BY c.name",
                        ProductCategory.class)
                .getResultList();
    }

    @Override
    public List<ProductCategory> getAllCategories() {
        return entityManager
                .createQuery("SELECT c FROM ProductCategory c ORDER BY c.name", ProductCategory.class)
                .getResultList();
    }

    @Override
    public Optional<ProductCategory> getById(Long id) {
        return Optional.ofNullable(entityManager.find(ProductCategory.class, id));
    }

    @Override
    public Optional<ProductCategory> getByName(String name) {
        try {
            return Optional.of(
                    entityManager
                            .createQuery(
                                    "SELECT c FROM ProductCategory c WHERE LOWER(c.name) = LOWER(:name)",
                                    ProductCategory.class)
                            .setParameter("name", name.trim())
                            .getSingleResult());
        } catch (NoResultException exception) {
            return Optional.empty();
        }
    }

    @Override
    public long countProductReferences(String name) {
        return entityManager
                .createQuery(
                        "SELECT COUNT(p) FROM Product p WHERE LOWER(p.category) = LOWER(:name)",
                        Long.class)
                .setParameter("name", name)
                .getSingleResult();
    }

    @Override
    public void save(ProductCategory category) {
        entityManager.persist(category);
        entityManager.flush();
    }
}
