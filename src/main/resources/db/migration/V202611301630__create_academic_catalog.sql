-- Tao bang danh muc Khoa/Nganh va Hoc phan theo tung Khoa/Nganh (Admin import CSV)
CREATE TABLE faculties (
    id         BIGINT       AUTO_INCREMENT PRIMARY KEY,
    name       VARCHAR(100) NOT NULL,
    created_at DATETIME(6)  NOT NULL,
    CONSTRAINT uq_faculties_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE catalog_subjects (
    id           BIGINT       AUTO_INCREMENT PRIMARY KEY,
    faculty_id   BIGINT       NOT NULL,
    subject_code VARCHAR(30)  NOT NULL,
    subject_name VARCHAR(120) NOT NULL,
    CONSTRAINT uq_catalog_subject UNIQUE (faculty_id, subject_code),
    CONSTRAINT fk_catalog_subjects_faculty FOREIGN KEY (faculty_id) REFERENCES faculties (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_catalog_subjects_faculty ON catalog_subjects (faculty_id);
CREATE INDEX idx_catalog_subjects_code ON catalog_subjects (subject_code);
