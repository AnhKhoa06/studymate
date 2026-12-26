-- Bo sung check-in QR/ma 6 so, he thong diem uy tin va bao cao su co phong hoc
ALTER TABLE bookings
    ADD COLUMN check_in_code VARCHAR(6) NULL AFTER reviewed_at,
    ADD COLUMN checked_in_at DATETIME(6) NULL AFTER check_in_code,
    ADD COLUMN checked_in_by_user_id BIGINT NULL AFTER checked_in_at,
    ADD CONSTRAINT fk_bookings_checked_in_by FOREIGN KEY (checked_in_by_user_id) REFERENCES users (id);

CREATE INDEX idx_bookings_checkin_code ON bookings (check_in_code);

CREATE TABLE booking_reputations (
    user_id    BIGINT      NOT NULL PRIMARY KEY,
    score      INT         NOT NULL DEFAULT 100,
    updated_at DATETIME(6) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT fk_booking_reputations_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_booking_reputations_score CHECK (score BETWEEN 0 AND 100)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE reputation_logs (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    booking_id  BIGINT       NULL,
    delta       INT          NOT NULL,
    score_after INT          NOT NULL,
    reason      VARCHAR(255) NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_reputation_logs_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_reputation_logs_booking FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_reputation_logs_user_created ON reputation_logs (user_id, created_at);

CREATE TABLE room_issue_reports (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id             BIGINT       NOT NULL,
    booking_id          BIGINT       NULL,
    reported_by_user_id BIGINT       NOT NULL,
    category            VARCHAR(50)  NOT NULL,
    description         VARCHAR(500) NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    resolved_by_user_id BIGINT       NULL,
    resolved_at         DATETIME(6)  NULL,
    created_at          DATETIME(6)  NOT NULL,
    CONSTRAINT fk_room_issues_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_room_issues_booking FOREIGN KEY (booking_id) REFERENCES bookings (id) ON DELETE SET NULL,
    CONSTRAINT fk_room_issues_reporter FOREIGN KEY (reported_by_user_id) REFERENCES users (id),
    CONSTRAINT fk_room_issues_resolver FOREIGN KEY (resolved_by_user_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_room_issues_room_status ON room_issue_reports (room_id, status);
CREATE INDEX idx_room_issues_status_created ON room_issue_reports (status, created_at);
