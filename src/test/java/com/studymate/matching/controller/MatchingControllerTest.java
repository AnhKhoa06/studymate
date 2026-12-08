package com.studymate.matching.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.user.dto.SubjectDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.StudyGoal;
import com.studymate.user.service.ProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.eq;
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
    void getMatching_studentSeesDatabaseProfilesAndNoContactInformation() throws Exception {
        CurrentUser principal = studentPrincipal();
        when(profileService.getProfileForUser(42L)).thenReturn(requesterProfile());
        when(profileService.searchCandidateProfiles(eq(42L), eq(""), eq("")))
                .thenReturn(List.of(candidateProfile()));

        mockMvc.perform(get("/matching").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(view().name("matching/index"))
                .andExpect(model().attributeExists("resultsPage", "faculty", "subject"))
                .andExpect(content().string(containsString("Kết quả được lọc theo hồ sơ học tập")))
                .andExpect(content().string(containsString("Ứng viên từ hồ sơ")))
                .andExpect(content().string(not(containsString("candidate@studymate.test"))));
    }

    @Test
    void getMatching_passesFiltersAndCurrentUserIdToProfileService() throws Exception {
        CurrentUser principal = studentPrincipal();
        when(profileService.getProfileForUser(42L)).thenReturn(requesterProfile());
        when(profileService.searchCandidateProfiles(42L, "CNTT", "OOP"))
                .thenReturn(List.of(candidateProfile()));

        mockMvc.perform(get("/matching")
                        .with(user(principal))
                        .param("faculty", " CNTT ")
                        .param("subject", " OOP "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ứng viên từ hồ sơ")));
    }

    @Test
    void getMatching_paginatesCandidatesReturnedByProfileService() throws Exception {
        CurrentUser principal = studentPrincipal();
        when(profileService.getProfileForUser(42L)).thenReturn(requesterProfile());
        List<ProfileViewDto> candidates = IntStream.rangeClosed(1, 6)
                .mapToObj(index -> candidateProfile(80L + index, "Ứng viên " + index))
                .toList();
        when(profileService.searchCandidateProfiles(42L, "", "")).thenReturn(candidates);

        MvcResult result = mockMvc.perform(get("/matching").with(user(principal)))
                .andExpect(status().isOk())
                .andReturn();

        Page<?> resultsPage = (Page<?>) result.getModelAndView().getModel().get("resultsPage");
        assertThat(resultsPage.getNumberOfElements()).isEqualTo(5);
        assertThat(resultsPage.getTotalElements()).isEqualTo(6);
        assertThat(resultsPage.getTotalPages()).isEqualTo(2);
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

    private ProfileViewDto candidateProfile() {
        return candidateProfile(84L, "Ứng viên từ hồ sơ");
    }

    private ProfileViewDto candidateProfile(Long userId, String name) {
        return new ProfileViewDto(
                userId,
                name,
                "candidate@studymate.test",
                Role.STUDENT,
                "Công nghệ thông tin",
                "D21",
                AcademicLevel.INTERMEDIATE,
                StudyGoal.PROJECT,
                null,
                List.of(new SubjectDto("OOP", "Lập trình hướng đối tượng")),
                List.of(),
                null
        );
    }
}
