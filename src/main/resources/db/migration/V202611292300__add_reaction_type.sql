-- Thêm loại emoji cho reaction (mặc định ❤️ cho dữ liệu cũ)
ALTER TABLE chat_message_reactions ADD COLUMN reaction_type VARCHAR(10) NOT NULL DEFAULT '❤️' AFTER user_id;
