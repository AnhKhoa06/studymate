-- Hỗ trợ đếm số lần thả cùng một emoji (spam reaction) trên mỗi user/tin nhắn
ALTER TABLE chat_message_reactions ADD COLUMN reaction_count INT NOT NULL DEFAULT 1 AFTER reaction_type;
