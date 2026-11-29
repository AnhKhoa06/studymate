-- Thêm cột reply_to_id cho tính năng trả lời tin nhắn
ALTER TABLE chat_messages ADD COLUMN reply_to_id BIGINT NULL AFTER image_url;
ALTER TABLE chat_messages ADD CONSTRAINT fk_chat_messages_reply
    FOREIGN KEY (reply_to_id) REFERENCES chat_messages(id) ON DELETE SET NULL;

-- Bảng lưu lượt thả tim (mỗi user chỉ thả 1 lần / tin nhắn)
CREATE TABLE chat_message_reactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    message_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_reaction_message FOREIGN KEY (message_id) REFERENCES chat_messages(id) ON DELETE CASCADE,
    CONSTRAINT fk_reaction_user FOREIGN KEY (user_id) REFERENCES users(id),
    UNIQUE KEY uq_reaction_message_user (message_id, user_id)
);

CREATE INDEX idx_reaction_message ON chat_message_reactions(message_id);
