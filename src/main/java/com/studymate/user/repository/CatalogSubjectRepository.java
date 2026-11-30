package com.studymate.user.repository;

import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.entity.CatalogSubject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CatalogSubjectRepository extends JpaRepository<CatalogSubject, Long> {

    List<CatalogSubject> findByFacultyId(Long facultyId);

    @Query("""
            SELECT new com.studymate.user.dto.CatalogSubjectDto(cs.id, f.name, cs.subjectCode, cs.subjectName)
            FROM CatalogSubject cs
            JOIN cs.faculty f
            WHERE LOWER(f.name) = LOWER(:facultyName)
            ORDER BY cs.subjectCode ASC, cs.subjectName ASC
            """)
    List<CatalogSubjectDto> findByFacultyNameIgnoreCase(@Param("facultyName") String facultyName);

    @Query("""
            SELECT new com.studymate.user.dto.CatalogSubjectDto(cs.id, f.name, cs.subjectCode, cs.subjectName)
            FROM CatalogSubject cs
            JOIN cs.faculty f
            WHERE (:facultyName IS NULL OR LOWER(f.name) = LOWER(:facultyName))
              AND (:keyword IS NULL OR LOWER(cs.subjectCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(cs.subjectName) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY f.name ASC, cs.subjectCode ASC
            """)
    Page<CatalogSubjectDto> searchCatalogSubjects(@Param("facultyName") String facultyName,
                                                  @Param("keyword") String keyword,
                                                  Pageable pageable);
}
