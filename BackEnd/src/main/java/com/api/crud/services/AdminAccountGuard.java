package com.api.crud.services;

import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.models.entity.UserModel;
import com.api.crud.models.enums.AccountStatus;
import com.api.crud.repositories.RoleDao;
import com.api.crud.repositories.UserDao;

import org.springframework.stereotype.Service;

@Service
public class AdminAccountGuard {

    private static final String ADMIN_ROLE = "ADMIN";

    private final RoleDao roles;
    private final UserDao users;

    public AdminAccountGuard(RoleDao roles, UserDao users) {
        this.roles = roles;
        this.users = users;
    }

    public void lockAdminRole() {
        roles.lockByName(ADMIN_ROLE);
    }

    public void ensureAnActiveAdminRemains(UserModel target, AccountStatus nextStatus) {
        if (target.getStatus() != AccountStatus.ACTIVE
                || nextStatus == AccountStatus.ACTIVE
                || !target.getRoleNames().contains(ADMIN_ROLE)) return;

        if (users.countUsersWithRoleAndStatus(ADMIN_ROLE, AccountStatus.ACTIVE) <= 1) {
            throw new BusinessConflictException(
                    "No se puede desactivar ni quitar el rol del ultimo ADMIN activo");
        }
    }
}
