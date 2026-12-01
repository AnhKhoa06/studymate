-- Tao bang reminder_logs cho module insight de chong gui trung nhac lich qua email
CREATE TABLE reminder_logs (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id        BIGINT      NOT NULL,
    recipient_user_id BIGINT      NOT NULL,
    reminder_type     VARCHAR(30) NOT NULL,
    target_start_time DATETIME(6) NOT NULL,
    sent_at           DATETIME(6) NOT NULL,
    status            VARCHAR(20) NOT NULL,
    CONSTRAINT uq_reminder_dedup UNIQUE (booking_id, recipient_user_id, reminder_type, target_start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_reminder_logs_user_sent ON reminder_logs (recipient_user_id, sent_at);
CREATE INDEX idx_reminder_logs_booking ON reminder_logs (booking_id);
