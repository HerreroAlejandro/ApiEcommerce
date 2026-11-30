package com.api.crud.services;

import com.api.crud.DTO.UserDetailAdminResponseDTO;
import com.api.crud.DTO.UserRoleAuditResponseDTO;
import com.api.crud.DTO.UserRoleUpdateRequestDTO;
import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.ForbiddenOperationException;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.exceptions.UnauthenticatedException;
import com.api.crud.models.entity.Role;
import com.api.crud.models.entity.UserModel;
import com.api.crud.models.entity.UserRoleAudit;
import com.api.crud.models.enums.AccountStatus;
import com.api.crud.repositories.RoleDao;
import com.api.crud.repositories.UserDao;
import com.api.crud.repositories.UserRoleAuditDao;

import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class UserRoleService {

    private static final Set<String> FIXED_ROLES =
            Set.of("ADMIN", "SUPPORT", "CLIENT", "SELLER");

    private final UserDao users;
    private final RoleDao roles;
    private final UserRoleAuditDao audit;
    private final AdminAccountGuard adminAccountGuard;
    private final ModelMapper mapper;

    public UserRoleService(
            UserDao users,
            RoleDao roles,
            UserRoleAuditDao audit,
            AdminAccountGuard adminAccountGuard,
            ModelMapper mapper) {
        this.users = users;
        this.roles = roles;
        this.audit = audit;
        this.adminAccountGuard = adminAccountGuard;
        this.mapper = mapper;
    }

    @Transactional
    public UserDetailAdminResponseDTO updateRoles(
            String actorEmail, Long userId, UserRoleUpdateRequestDTO request) {
        UserModel actor =
                users.getUserByEmail(actorEmail).orElseThrow(UnauthenticatedException::new);
        if (actor.getStatus() != AccountStatus.ACTIVE) throw new UnauthenticatedException();
        if (!actor.getRoleNames().contains("ADMIN")) throw new ForbiddenOperationException();
        if (actor.getId() == userId)
            throw new BusinessConflictException("No puede modificar sus propios roles");

        if (request == null || request.getRoles() == null || request.getReason() == null)
            throw new InvalidRequestException("Debe indicar los roles y el motivo del cambio");

        Set<String> requested = normalize(request.getRoles());
        if (requested.isEmpty() || !FIXED_ROLES.containsAll(requested))
            throw new InvalidRequestException("Solo se pueden asignar los roles fijos del sistema");
        String reason = request.getReason().trim();
        if (reason.isEmpty()) throw new InvalidRequestException("El motivo es obligatorio");

        // Serializes role changes and account deactivation checks involving the last ADMIN.
        adminAccountGuard.lockAdminRole();
        UserModel target = users.lockUserById(userId);
        Set<String> previous = normalize(target.getRoleNames());
        if (previous.equals(requested)) return mapper.map(target, UserDetailAdminResponseDTO.class);

        if (previous.contains("ADMIN") && !requested.contains("ADMIN"))
            adminAccountGuard.ensureAnActiveAdminRemains(target, AccountStatus.DEACTIVATED);

        Set<Role> assignedRoles =
                requested.stream()
                        .map(
                                name ->
                                        roles.getRoleByName(name)
                                                .orElseThrow(
                                                        () ->
                                                                new ResourceNotFoundException(
                                                                        "Rol " + name + " no encontrado")))
                        .collect(Collectors.toCollection(LinkedHashSet::new));

        UserRoleAudit entry = new UserRoleAudit();
        entry.setUserId(target.getId());
        entry.setActorUserId(actor.getId());
        entry.setPreviousRoles(String.join(",", previous));
        entry.setNewRoles(String.join(",", requested));
        entry.setReason(reason);
        entry.setCreatedAt(LocalDateTime.now());

        target.setRoles(assignedRoles);
        target.setAuthVersion(Math.incrementExact(target.getAuthVersion()));
        users.update(target);
        audit.save(entry);
        return mapper.map(target, UserDetailAdminResponseDTO.class);
    }

    @Transactional(readOnly = true)
    public Page<UserRoleAuditResponseDTO> getHistory(Long userId, Pageable pageable) {
        users.getUserById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        return audit.getHistory(userId, pageable)
                .map(entry -> mapper.map(entry, UserRoleAuditResponseDTO.class));
    }

    private Set<String> normalize(Collection<String> names) {
        return names.stream()
                .sorted(Comparator.naturalOrder())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
