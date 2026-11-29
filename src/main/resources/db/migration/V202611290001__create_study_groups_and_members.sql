-- Tao bang nhom hoc tap va thanh vien nhom (module group cua Huy)
CREATE TABLE study_groups (
    id           BIGINT       AUTO_INCREMENT PRIMARY KEY,
    name         VARCHAR(100) NOT NULL,
    subject_code VARCHAR(30)  NOT NULL,
    subject_name VARCHAR(120) NOT NULL,
    max_members  INT          NOT NULL DEFAULT 10,
    description  VARCHAR(500) NULL,
    leader_id    BIGINT       NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    CONSTRAINT fk_study_groups_leader FOREIGN KEY (leader_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_study_groups_leader  ON study_groups (leader_id);
CREATE INDEX idx_study_groups_subject ON study_groups (subject_code);

-- Truong nhom (leader_id) cung co ban ghi trong group_members de don gian hoa truy van thanh vien
CREATE TABLE group_members (
    id        BIGINT      AUTO_INCREMENT PRIMARY KEY,
    group_id  BIGINT      NOT NULL,
    user_id   BIGINT      NOT NULL,
    joined_at DATETIME(6) NOT NULL,
    CONSTRAINT uq_group_members_group_user UNIQUE (group_id, user_id),
    CONSTRAINT fk_group_members_group FOREIGN KEY (group_id) REFERENCES study_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_group_members_user  FOREIGN KEY (user_id)  REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_group_members_user ON group_members (user_id);
