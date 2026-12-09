package com.api.crud.DTO;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class UserRoleAuditResponseDTO {
    private Long id;
    private Long actorUserId;
    private String previousRoles;
    private String newRoles;
    private String reason;
    private LocalDateTime createdAt;
}
