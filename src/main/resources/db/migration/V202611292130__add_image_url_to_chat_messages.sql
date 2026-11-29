-- Them cot image_url de ho tro gui va chia se anh trong chat nhom
ALTER TABLE chat_messages
    ADD COLUMN image_url VARCHAR(500) NULL AFTER content;
