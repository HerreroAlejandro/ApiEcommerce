package com.api.crud.services;

import com.api.crud.exceptions.ForbiddenOperationException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.UserModel;
import com.api.crud.models.enums.AccountStatus;
import com.api.crud.repositories.UserDao;
import org.springframework.stereotype.Component;

@Component
public class RefundAdminAccess {
    private final UserDao users;

    public RefundAdminAccess(UserDao users) {
        this.users = users;
    }

    UserModel requireAdmin(String email) {
        UserModel actor = users.getUserByEmail(email).orElseThrow(UnauthenticatedException::new);
        if (actor.getStatus() != AccountStatus.ACTIVE) throw new UnauthenticatedException();
        if (!actor.getRoleNames().contains("ADMIN")) throw new ForbiddenOperationException();
        return actor;
    }
}
