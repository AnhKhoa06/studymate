package com.studymate.matching.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.StudyGoal;
import com.studymate.user.service.ProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MatchingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProfileService profileService;

    @Test
    void getMatching_unauthenticated_redirectsToLogin() throws Exception {
        mockMvc.perform(get("/matching"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void getMatching_nonStudentIsForbidden() throws Exception {
        mockMvc.perform(get("/matching").with(user("manager").roles("MANAGER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void getMatching_studentSeesMockResultsAndNoContactInformation() throws Exception {
        CurrentUser principal = studentPrincipal();
        when(profileService.getProfileForUser(42L)).thenReturn(requesterProfile());

        mockMvc.perform(get("/matching").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(view().name("matching/index"))
                .andExpect(model().attributeExists("resultsPage", "facultyOptions"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("dữ liệu minh họa")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Nguyễn Minh Anh")))
                .andExpect(content().string(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("@example.invalid"))));
    }

    private CurrentUser studentPrincipal() {
        return new CurrentUser(
                42L,
                "student@studymate.test",
                "hashed",
                "Sinh viên kiểm thử",
                Role.STUDENT,
                true,
                List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))
        );
    }

    private ProfileViewDto requesterProfile() {
        return new ProfileViewDto(
                42L,
                "Sinh viên kiểm thử",
                "private-student@studymate.test",
                Role.STUDENT,
                "Công nghệ thông tin",
                "D22",
                AcademicLevel.INTERMEDIATE,
                StudyGoal.PROJECT,
                null,
                List.of(),
                List.of(),
                null
        );
    }
}
