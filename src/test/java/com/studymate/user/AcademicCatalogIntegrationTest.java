package com.studymate.user;

import com.studymate.common.security.CurrentUser;
import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.StudentProfile;
import com.studymate.user.entity.User;
import com.studymate.user.repository.CatalogSubjectRepository;
import com.studymate.user.repository.FacultyRepository;
import com.studymate.user.repository.StudentProfileRepository;
import com.studymate.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AcademicCatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StudentProfileRepository profileRepository;

    @Autowired
    private FacultyRepository facultyRepository;

    @Autowired
    private CatalogSubjectRepository catalogSubjectRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @AfterEach
    void tearDown() {
        catalogSubjectRepository.deleteAll();
        facultyRepository.deleteAll();
        profileRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void catalogEndpointsRequireAdminRole() throws Exception {
        User student = saveUser("student.catalog@studymate.edu.vn", Role.STUDENT);

        mockMvc.perform(get("/admin/catalog"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        mockMvc.perform(get("/admin/catalog").with(user(principalOf(student))))
                .andExpect(status().isForbidden());

        MockMultipartFile file = new MockMultipartFile(
                "file", "qnu.csv", "text/csv",
                "faculty_name,subject_code,subject_name\nCNTT,1050045,OOP\n".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/admin/catalog/import")
                        .file(file)
                        .with(user(principalOf(student)))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanImportCsvUpsertAndStudentSeesFilteredSubjectsInGroupPage() throws Exception {
        User admin = saveUser("admin.catalog@studymate.edu.vn", Role.ADMIN);
        User student = saveUser("sv.catalog@studymate.edu.vn", Role.STUDENT);

        String csvInitial = "\uFEFF"
                + "faculty_name,subject_code,subject_name\n"
                + "Công nghệ thông tin,1130299,Triết học Mác-Lênin\n"
                + "Công nghệ thông tin,1050045,\"Phát triển phần mềm, hướng đối tượng\"\n"
                + "Kế toán,1020031,Nguyên lý kế toán\n";

        MockMultipartFile firstFile = new MockMultipartFile(
                "file", "qnu_initial.csv", "text/csv",
                csvInitial.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/admin/catalog/import")
                        .file(firstFile)
                        .with(user(principalOf(admin)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/catalog"))
                .andExpect(flash().attributeExists("successMessage"));

        assertThat(facultyRepository.count()).isEqualTo(2);
        assertThat(catalogSubjectRepository.count()).isEqualTo(3);

        // Re-import: 1 unchanged, 1 updated name, 1 new subject
        String csvUpdate = "faculty_name,subject_code,subject_name\n"
                + "Công nghệ thông tin,1130299,Triết học Mác-Lênin\n"
                + "Công nghệ thông tin,1050045,Phát triển phần mềm hướng đối tượng\n"
                + "Công nghệ thông tin,1050012,Cấu trúc dữ liệu và giải thuật\n";

        MockMultipartFile secondFile = new MockMultipartFile(
                "file", "qnu_update.csv", "text/csv",
                csvUpdate.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/admin/catalog/import")
                        .file(secondFile)
                        .with(user(principalOf(admin)))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/catalog"));

        List<CatalogSubjectDto> itSubjects = catalogSubjectRepository.findByFacultyNameIgnoreCase("Công nghệ thông tin");
        assertThat(itSubjects).hasSize(3);
        assertThat(itSubjects).extracting(CatalogSubjectDto::subjectCode)
                .containsExactly("1050012", "1050045", "1130299");
        assertThat(itSubjects).filteredOn(s -> "1050045".equals(s.subjectCode()))
                .first()
                .extracting(CatalogSubjectDto::subjectName)
                .isEqualTo("Phát triển phần mềm hướng đối tượng");

        // Save student profile with faculty = Công nghệ thông tin
        StudentProfile profile = new StudentProfile();
        profile.setUser(student);
        profile.setFaculty("Công nghệ thông tin");
        profile.setUpdatedAt(LocalDateTime.now());
        profileRepository.save(profile);

        // Profile page receives all imported faculties
        mockMvc.perform(get("/profile").with(user(principalOf(student))))
                .andExpect(status().isOk())
                .andExpect(model().attribute("faculties", List.of("Công nghệ thông tin", "Kế toán")));

        // Group creation page receives only subjects for student's faculty
        mockMvc.perform(get("/groups").with(user(principalOf(student))))
                .andExpect(status().isOk())
                .andExpect(model().attribute("studentFaculty", "Công nghệ thông tin"))
                .andExpect(model().attribute("facultySubjects", itSubjects));
    }

    private User saveUser(String email, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("Password123!"));
        u.setFullName("Test User");
        u.setRole(role);
        u.setEnabled(true);
        u.setCreatedAt(java.time.LocalDateTime.now());
        return userRepository.save(u);
    }

    private CurrentUser principalOf(User user) {
        return new CurrentUser(
                user.getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getFullName(),
                user.getRole(),
                user.isEnabled(),
                true,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
    }
}
