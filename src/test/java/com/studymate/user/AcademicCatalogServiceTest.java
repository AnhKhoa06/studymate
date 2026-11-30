package com.studymate.user;

import com.studymate.user.dto.CatalogImportResultDto;
import com.studymate.user.entity.CatalogSubject;
import com.studymate.user.entity.Faculty;
import com.studymate.user.repository.CatalogSubjectRepository;
import com.studymate.user.repository.FacultyRepository;
import com.studymate.user.service.AcademicCatalogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AcademicCatalogServiceTest {

    @Mock
    private FacultyRepository facultyRepository;

    @Mock
    private CatalogSubjectRepository catalogSubjectRepository;

    @Test
    void importCsvParsesBomQuotesAndUpsertsWithoutDuplicates() {
        AcademicCatalogService service = new AcademicCatalogService(facultyRepository, catalogSubjectRepository);

        Faculty existingFaculty = facultyWithId(1L, "Công nghệ thông tin");
        CatalogSubject existingSubject = new CatalogSubject(existingFaculty, "1050045", "OOP cũ");

        when(facultyRepository.findAll()).thenReturn(List.of(existingFaculty));
        when(catalogSubjectRepository.findByFacultyId(1L)).thenReturn(List.of(existingSubject));

        AtomicLong facultyIdSeq = new AtomicLong(2L);
        when(facultyRepository.save(any(Faculty.class))).thenAnswer(inv -> {
            Faculty f = inv.getArgument(0);
            return facultyWithId(facultyIdSeq.getAndIncrement(), f.getName());
        });
        when(catalogSubjectRepository.save(any(CatalogSubject.class))).thenAnswer(inv -> inv.getArgument(0));

        String csv = "\uFEFF"
                + "faculty_name,subject_code,subject_name\n"
                + "Công nghệ thông tin,1050045,\"Phát triển phần mềm, hướng đối tượng\"\n"
                + "Công nghệ thông tin,1050012,Cấu trúc dữ liệu và giải thuật\n"
                + "Kế toán,1020031,Nguyên lý kế toán\n"
                + "Kế toán,,Thiếu mã học phần\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "qnu.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));

        CatalogImportResultDto result = service.importCsv(file);

        assertThat(result.totalRows()).isEqualTo(4);
        assertThat(result.facultiesAdded()).isEqualTo(1);
        assertThat(result.subjectsAdded()).isEqualTo(2);
        assertThat(result.subjectsUpdated()).isEqualTo(1);
        assertThat(result.skippedRows()).isEqualTo(1);
        assertThat(result.errors()).hasSize(1);
        assertThat(existingSubject.getSubjectName()).isEqualTo("Phát triển phần mềm, hướng đối tượng");
    }

    @Test
    void importCsvRejectsEmptyFile() {
        AcademicCatalogService service = new AcademicCatalogService(facultyRepository, catalogSubjectRepository);
        MockMultipartFile empty = new MockMultipartFile("file", "empty.csv", "text/csv", new byte[0]);

        assertThatThrownBy(() -> service.importCsv(empty))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("không rỗng");
    }

    private Faculty facultyWithId(Long id, String name) {
        Faculty f = new Faculty(name);
        try {
            var field = Faculty.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(f, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return f;
    }
}
