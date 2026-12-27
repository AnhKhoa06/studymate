-- Tao bang cong viec nhom (group_tasks) va binh chon chot lich hop nhom (group_schedule_polls)
CREATE TABLE group_tasks (
    id                 BIGINT       AUTO_INCREMENT PRIMARY KEY,
    group_id           BIGINT       NOT NULL,
    title              VARCHAR(255) NOT NULL,
    assignee_user_id   BIGINT       NULL,
    due_date           DATE         NULL,
    completed          BOOLEAN      NOT NULL DEFAULT FALSE,
    source_type        VARCHAR(20)  NOT NULL DEFAULT 'MANUAL',
    created_by_user_id BIGINT       NOT NULL,
    created_at         DATETIME(6)  NOT NULL,
    updated_at         DATETIME(6)  NOT NULL,
    CONSTRAINT fk_group_tasks_group      FOREIGN KEY (group_id) REFERENCES study_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_group_tasks_assignee   FOREIGN KEY (assignee_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_group_tasks_created_by FOREIGN KEY (created_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_group_tasks_group_completed ON group_tasks (group_id, completed);
CREATE INDEX idx_group_tasks_assignee ON group_tasks (assignee_user_id);

CREATE TABLE group_schedule_polls (
    id                 BIGINT       AUTO_INCREMENT PRIMARY KEY,
    group_id           BIGINT       NOT NULL,
    title              VARCHAR(200) NOT NULL,
    status             VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    selected_option_id BIGINT       NULL,
    created_by_user_id BIGINT       NOT NULL,
    closed_at          DATETIME(6)  NULL,
    created_at         DATETIME(6)  NOT NULL,
    CONSTRAINT fk_schedule_polls_group      FOREIGN KEY (group_id) REFERENCES study_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_schedule_polls_created_by FOREIGN KEY (created_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_schedule_polls_group_status ON group_schedule_polls (group_id, status);

CREATE TABLE group_schedule_poll_options (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    poll_id      BIGINT NOT NULL,
    meeting_date DATE   NOT NULL,
    start_time   TIME   NOT NULL,
    end_time     TIME   NOT NULL,
    CONSTRAINT fk_poll_options_poll FOREIGN KEY (poll_id) REFERENCES group_schedule_polls (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_poll_options_poll ON group_schedule_poll_options (poll_id);

CREATE TABLE group_schedule_poll_votes (
    id         BIGINT      AUTO_INCREMENT PRIMARY KEY,
    option_id  BIGINT      NOT NULL,
    user_id    BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uq_poll_votes_option_user UNIQUE (option_id, user_id),
    CONSTRAINT fk_poll_votes_option FOREIGN KEY (option_id) REFERENCES group_schedule_poll_options (id) ON DELETE CASCADE,
    CONSTRAINT fk_poll_votes_user   FOREIGN KEY (user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_poll_votes_user ON group_schedule_poll_votes (user_id);
