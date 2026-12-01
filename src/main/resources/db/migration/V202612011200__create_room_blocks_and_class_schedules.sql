-- Khóa phòng thủ công theo khung giờ (dạy bù, thi...)
CREATE TABLE room_blocks (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id            BIGINT       NOT NULL,
    start_time         DATETIME(6)  NOT NULL,
    end_time           DATETIME(6)  NOT NULL,
    reason             VARCHAR(255) NOT NULL,
    created_by_user_id BIGINT       NOT NULL,
    created_at         DATETIME(6)  NOT NULL,
    CONSTRAINT fk_room_blocks_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT fk_room_blocks_creator FOREIGN KEY (created_by_user_id) REFERENCES users (id),
    CONSTRAINT chk_room_blocks_time CHECK (end_time > start_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_room_blocks_room_time ON room_blocks (room_id, start_time, end_time);

-- Lịch học chính khóa lặp hằng tuần (import từ Phòng Đào tạo). day_of_week theo ISO: 1 = Thứ hai ... 7 = Chủ nhật
CREATE TABLE room_class_schedules (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    room_id     BIGINT       NOT NULL,
    day_of_week INT          NOT NULL,
    start_time  TIME         NOT NULL,
    end_time    TIME         NOT NULL,
    subject     VARCHAR(150) NOT NULL,
    start_date  DATE         NOT NULL,
    end_date    DATE         NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT fk_room_class_schedules_room FOREIGN KEY (room_id) REFERENCES rooms (id) ON DELETE CASCADE,
    CONSTRAINT chk_room_class_schedules_day CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT chk_room_class_schedules_time CHECK (end_time > start_time),
    CONSTRAINT chk_room_class_schedules_date CHECK (end_date >= start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_room_class_schedules_room_day ON room_class_schedules (room_id, day_of_week, start_date, end_date);