package com.studymate.user.repository;

import com.studymate.user.dto.FacultyOptionDto;
import com.studymate.user.entity.Faculty;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface FacultyRepository extends JpaRepository<Faculty, Long> {

    List<Faculty> findAllByOrderByNameAsc();

    Optional<Faculty> findByNameIgnoreCase(String name);

    @Query("""
            SELECT new com.studymate.user.dto.FacultyOptionDto(f.id, f.name, COUNT(cs.id))
            FROM Faculty f
            LEFT JOIN CatalogSubject cs ON cs.faculty = f
            GROUP BY f.id, f.name
            ORDER BY f.name ASC
            """)
    List<FacultyOptionDto> findAllWithSubjectCount();
}
