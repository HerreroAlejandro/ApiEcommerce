package com.api.crud.repositories;

import com.api.crud.models.entity.UserRoleAudit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UserRoleAuditDao {
    void save(UserRoleAudit audit);

    Page<UserRoleAudit> getHistory(Long userId, Pageable pageable);
}
