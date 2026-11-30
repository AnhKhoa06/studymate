package com.studymate.user.service;

import com.studymate.user.dto.CatalogImportResultDto;
import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.dto.FacultyOptionDto;
import com.studymate.user.entity.CatalogSubject;
import com.studymate.user.entity.Faculty;
import com.studymate.user.repository.CatalogSubjectRepository;
import com.studymate.user.repository.FacultyRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AcademicCatalogService {

    private static final int MAX_ERROR_MESSAGES = 20;
    private static final int MAX_FACULTY_LENGTH = 100;
    private static final int MAX_CODE_LENGTH = 30;
    private static final int MAX_NAME_LENGTH = 120;

    private final FacultyRepository facultyRepository;
    private final CatalogSubjectRepository catalogSubjectRepository;

    public AcademicCatalogService(FacultyRepository facultyRepository,
                                  CatalogSubjectRepository catalogSubjectRepository) {
        this.facultyRepository = facultyRepository;
        this.catalogSubjectRepository = catalogSubjectRepository;
    }

    @Transactional(readOnly = true)
    public List<String> getAllFacultyNames() {
        return facultyRepository.findAllByOrderByNameAsc()
                .stream()
                .map(Faculty::getName)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FacultyOptionDto> getAllFacultiesWithCount() {
        return facultyRepository.findAllWithSubjectCount();
    }

    @Transactional(readOnly = true)
    public List<CatalogSubjectDto> getSubjectsByFacultyName(String facultyName) {
        if (facultyName == null || facultyName.isBlank()) {
            return List.of();
        }
        return catalogSubjectRepository.findByFacultyNameIgnoreCase(facultyName.trim());
    }

    @Transactional(readOnly = true)
    public Page<CatalogSubjectDto> searchCatalogSubjects(String facultyName, String keyword, Pageable pageable) {
        String normalizedFaculty = blankToNull(facultyName);
        String normalizedKeyword = blankToNull(keyword);
        return catalogSubjectRepository.searchCatalogSubjects(normalizedFaculty, normalizedKeyword, pageable);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public CatalogImportResultDto importCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn file CSV không rỗng.");
        }

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            return importFromReader(reader);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Không thể đọc nội dung file CSV.", ex);
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void deleteSubject(Long subjectId) {
        if (!catalogSubjectRepository.existsById(subjectId)) {
            throw new IllegalArgumentException("Không tìm thấy học phần cần xóa.");
        }
        catalogSubjectRepository.deleteById(subjectId);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public void deleteFaculty(Long facultyId) {
        if (!facultyRepository.existsById(facultyId)) {
            throw new IllegalArgumentException("Không tìm thấy khoa/ngành cần xóa.");
        }
        facultyRepository.deleteById(facultyId);
    }

    public byte[] generateSampleCsv() {
        String content = "\uFEFF"
                + "faculty_name,subject_code,subject_name\r\n"
                + "Công nghệ thông tin,1130299,Triết học Mác-Lênin\r\n"
                + "Công nghệ thông tin,1050045,Phát triển phần mềm hướng đối tượng\r\n"
                + "Kế toán,1020031,Nguyên lý kế toán\r\n";
        return content.getBytes(StandardCharsets.UTF_8);
    }

    // Tach rieng logic doc Reader de unit test khong can tao MultipartFile gia
    CatalogImportResultDto importFromReader(BufferedReader reader) throws IOException {
        Map<String, Faculty> facultyCache = new HashMap<>();
        for (Faculty f : facultyRepository.findAll()) {
            facultyCache.put(normalizeKey(f.getName()), f);
        }
        Map<Long, Map<String, CatalogSubject>> subjectCache = new HashMap<>();

        int totalRows = 0;
        int facultiesAdded = 0;
        int subjectsAdded = 0;
        int subjectsUpdated = 0;
        int skippedRows = 0;
        List<String> errors = new ArrayList<>();

        char delimiter = ',';
        boolean firstNonEmptySeen = false;
        int lineNumber = 0;
        String rawLine;

        while ((rawLine = reader.readLine()) != null) {
            lineNumber++;
            if (lineNumber == 1 && rawLine.startsWith("\uFEFF")) {
                rawLine = rawLine.substring(1);
            }
            if (rawLine.isBlank()) {
                continue;
            }

            if (!firstNonEmptySeen) {
                firstNonEmptySeen = true;
                delimiter = detectDelimiter(rawLine);
                List<String> headerCols = parseCsvLine(rawLine, delimiter);
                if (!headerCols.isEmpty() && isHeaderColumn(headerCols.get(0))) {
                    continue;
                }
            }

            totalRows++;
            List<String> cols = parseCsvLine(rawLine, delimiter);
            if (cols.size() < 3) {
                skippedRows++;
                addError(errors, "Dòng " + lineNumber + ": thiếu cột (cần faculty_name, subject_code, subject_name).");
                continue;
            }

            String facultyName = cols.get(0).trim();
            String subjectCode = cols.get(1).trim();
            String subjectName = cols.get(2).trim();

            if (facultyName.isEmpty() || subjectCode.isEmpty() || subjectName.isEmpty()) {
                skippedRows++;
                addError(errors, "Dòng " + lineNumber + ": có cột bị bỏ trống.");
                continue;
            }
            if (facultyName.length() > MAX_FACULTY_LENGTH
                    || subjectCode.length() > MAX_CODE_LENGTH
                    || subjectName.length() > MAX_NAME_LENGTH) {
                skippedRows++;
                addError(errors, "Dòng " + lineNumber + ": dữ liệu vượt quá độ dài cho phép.");
                continue;
            }

            String facultyKey = normalizeKey(facultyName);
            Faculty faculty = facultyCache.get(facultyKey);
            if (faculty == null) {
                faculty = facultyRepository.save(new Faculty(facultyName));
                facultyCache.put(facultyKey, faculty);
                facultiesAdded++;
            }

            Map<String, CatalogSubject> facultySubjects = subjectCache.computeIfAbsent(faculty.getId(), id -> {
                Map<String, CatalogSubject> map = new HashMap<>();
                for (CatalogSubject cs : catalogSubjectRepository.findByFacultyId(id)) {
                    map.put(normalizeKey(cs.getSubjectCode()), cs);
                }
                return map;
            });

            String codeKey = normalizeKey(subjectCode);
            CatalogSubject existing = facultySubjects.get(codeKey);
            if (existing == null) {
                CatalogSubject created = catalogSubjectRepository.save(
                        new CatalogSubject(faculty, subjectCode, subjectName));
                facultySubjects.put(codeKey, created);
                subjectsAdded++;
            } else if (!existing.getSubjectName().equals(subjectName)
                    || !existing.getSubjectCode().equals(subjectCode)) {
                existing.setSubjectCode(subjectCode);
                existing.setSubjectName(subjectName);
                catalogSubjectRepository.save(existing);
                subjectsUpdated++;
            } else {
                skippedRows++;
            }
        }

        return new CatalogImportResultDto(
                totalRows,
                facultiesAdded,
                subjectsAdded,
                subjectsUpdated,
                skippedRows,
                errors
        );
    }

    private char detectDelimiter(String line) {
        return line.contains(";") && !line.contains(",") ? ';' : ',';
    }

    private boolean isHeaderColumn(String firstCell) {
        String normalized = firstCell.trim().toLowerCase(Locale.ROOT);
        return "faculty_name".equals(normalized) || "faculty".equals(normalized) || "khoa".equals(normalized);
    }

    // Ho tro dau ngoac kep RFC-4180 de ten mon hoc co dau phay khong bi tach nham cot
    List<String> parseCsvLine(String line, char delimiter) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == delimiter && !inQuotes) {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        cells.add(current.toString());
        return cells;
    }

    private void addError(List<String> errors, String message) {
        if (errors.size() < MAX_ERROR_MESSAGES) {
            errors.add(message);
        }
    }

    private String normalizeKey(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
