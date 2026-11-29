package com.studymate.group.repository;

import com.studymate.group.entity.StudyGroup;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StudyGroupRepository extends JpaRepository<StudyGroup, Long> {

    /** Dung de kiem tra truong nhom nhanh, tranh load ca entity. */
    boolean existsByIdAndLeaderId(Long id, Long leaderId);
}
