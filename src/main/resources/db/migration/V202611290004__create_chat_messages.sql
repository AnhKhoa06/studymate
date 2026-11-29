-- Tao bang tin nhan chat nhom (Buoc 5 - Huy)
CREATE TABLE chat_messages (
    id        BIGINT        AUTO_INCREMENT PRIMARY KEY,
    group_id  BIGINT        NOT NULL,
    sender_id BIGINT        NOT NULL,
    content   VARCHAR(2000) NOT NULL,
    sent_at   DATETIME(6)   NOT NULL,
    CONSTRAINT fk_chat_messages_group  FOREIGN KEY (group_id)  REFERENCES study_groups (id) ON DELETE CASCADE,
    CONSTRAINT fk_chat_messages_sender FOREIGN KEY (sender_id) REFERENCES users (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_chat_messages_group_sent ON chat_messages (group_id, sent_at DESC);
