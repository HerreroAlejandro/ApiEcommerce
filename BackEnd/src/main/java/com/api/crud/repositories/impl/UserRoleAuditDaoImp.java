package com.api.crud.repositories.impl;

import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.models.entity.UserRoleAudit;
import com.api.crud.repositories.UserRoleAuditDao;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
public class UserRoleAuditDaoImp implements UserRoleAuditDao {

    @PersistenceContext private EntityManager entityManager;

    @Override
    public void save(UserRoleAudit audit) {
        entityManager.persist(audit);
    }

    @Override
    public Page<UserRoleAudit> getHistory(Long userId, Pageable pageable) {
        if (pageable.getPageSize() > 100 || pageable.getOffset() > Integer.MAX_VALUE) {
            throw new InvalidRequestException("Paginacion fuera del limite");
        }
        var query =
                entityManager
                        .createQuery(
                                "SELECT a FROM UserRoleAudit a WHERE a.userId = :id "
                                        + "ORDER BY a.createdAt DESC, a.id DESC",
                                UserRoleAudit.class)
                        .setParameter("id", userId)
                        .setFirstResult((int) pageable.getOffset())
                        .setMaxResults(pageable.getPageSize());
        long count =
                entityManager
                        .createQuery(
                                "SELECT COUNT(a) FROM UserRoleAudit a WHERE a.userId = :id",
                                Long.class)
                        .setParameter("id", userId)
                        .getSingleResult();
        return new PageImpl<>(query.getResultList(), pageable, count);
    }
}
