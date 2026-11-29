package com.studymate.group.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

// Khong dung @Data de tranh equals/hashCode theo mo truong, dung @Getter/@Setter rieng
@Getter
@Setter
@Entity
@Table(name = "study_groups")
public class StudyGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "subject_code", nullable = false, length = 30)
    private String subjectCode;

    @Column(name = "subject_name", nullable = false, length = 120)
    private String subjectName;

    // So luong thanh vien toi da (bao gom ca truong nhom)
    @Column(name = "max_members", nullable = false)
    private int maxMembers = 10;

    @Column(length = 500)
    private String description;

    // userId cua truong nhom, tham chieu id — khong dung quan he JPA cheo module
    @Column(name = "leader_id", nullable = false)
    private Long leaderId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
