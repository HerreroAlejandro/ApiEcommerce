-- Schema for the administrator audit trail when a user's roles are changed.
-- ddl-auto=update may already have created this table; IF NOT EXISTS keeps it safe to rerun.
CREATE TABLE IF NOT EXISTS user_role_audit (
    id BIGINT NOT NULL AUTO_INCREMENT,
    userId BIGINT NOT NULL,
    actorUserId BIGINT NOT NULL,
    previousRoles VARCHAR(100) NOT NULL,
    newRoles VARCHAR(100) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    createdAt DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_user_role_audit_user_created (userId, createdAt, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
