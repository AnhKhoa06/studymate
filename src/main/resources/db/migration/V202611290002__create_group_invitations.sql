-- Tao bang loi moi vao nhom hoc tap (Buoc 3 - Huy)
CREATE TABLE group_invitations (
    id              BIGINT      AUTO_INCREMENT PRIMARY KEY,
    group_id        BIGINT      NOT NULL,
    invited_user_id BIGINT      NOT NULL,
    invited_by_id   BIGINT      NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at      DATETIME(6) NOT NULL,
    responded_at    DATETIME(6) NULL,
    CONSTRAINT uq_group_invitations_group_user UNIQUE (group_id, invited_user_id),
    CONSTRAINT fk_group_invitations_group  FOREIGN KEY (group_id)        REFERENCES study_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_group_invitations_target FOREIGN KEY (invited_user_id) REFERENCES users (id),
    CONSTRAINT fk_group_invitations_by     FOREIGN KEY (invited_by_id)   REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_group_invitations_target_status ON group_invitations (invited_user_id, status);
CREATE INDEX idx_group_invitations_group_status  ON group_invitations (group_id, status);
