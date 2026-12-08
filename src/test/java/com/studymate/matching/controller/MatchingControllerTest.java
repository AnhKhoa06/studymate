package com.studymate.matching.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import com.studymate.matching.dto.AiMatchSearchPlan;
import com.studymate.matching.service.MatchingAiSearchService;
import com.studymate.user.dto.AssistantResponseDto;
import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.dto.SubjectDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.AiRequestType;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.StudyGoal;
import com.studymate.user.service.AcademicCatalogService;
import com.studymate.user.service.AssistantService;
import com.studymate.user.service.ProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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

    @MockitoBean
    private AcademicCatalogService academicCatalogService;

    @MockitoBean
    private MatchingAiSearchService matchingAiSearchService;

    @MockitoBean
    private AssistantService assistantService;

    @MockitoBean
    private GroupService groupService;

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
                .andExpect(view().name("matching/list"))
                .andExpect(model().attributeExists("resultsPage", "faculty", "subject"))
                .andExpect(content().string(containsString("Ẩn thông tin liên hệ")))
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

    @Test
    void getSubjectsByFaculty_returnsCatalogSubjectsAsJson() throws Exception {
        when(academicCatalogService.getSubjectsByFacultyName("Công nghệ thông tin"))
                .thenReturn(List.of(new CatalogSubjectDto(1L, "Công nghệ thông tin", "IT001", "Lập trình hướng đối tượng")));

        mockMvc.perform(get("/matching/subjects")
                        .with(user(studentPrincipal()))
                        .param("faculty", "Công nghệ thông tin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].subjectCode").value("IT001"))
                .andExpect(jsonPath("$[0].subjectName").value("Lập trình hướng đối tượng"));
    }

    @Test
    void getMatching_withAiQuery_appliesExtractedFiltersAndShowsAiBanner() throws Exception {
        CurrentUser principal = studentPrincipal();
        when(profileService.getProfileForUser(42L)).thenReturn(requesterProfile());
        when(academicCatalogService.getAllFacultyNames()).thenReturn(List.of("Công nghệ thông tin"));
        when(matchingAiSearchService.interpretQuery(eq(42L), eq("Tìm bạn ôn thi OOP"), anyList()))
                .thenReturn(new AiMatchSearchPlan(
                        "Công nghệ thông tin",
                        "OOP",
                        StudyGoal.EXAM_PREP,
                        null,
                        List.of(2, 4),
                        "Khoa: Công nghệ thông tin · Môn: OOP · Mục tiêu: Ôn thi cuối kỳ",
                        true,
                        false
                ));
        when(profileService.searchCandidateProfiles(42L, "Công nghệ thông tin", "OOP"))
                .thenReturn(List.of(candidateProfile()));

        mockMvc.perform(get("/matching")
                        .with(user(principal))
                        .param("aiQuery", "Tìm bạn ôn thi OOP"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("aiPlan"))
                .andExpect(content().string(containsString("AI phân tích yêu cầu")))
                .andExpect(content().string(containsString("Ứng viên từ hồ sơ")));
    }

    @Test
    void explainMatchWithAi_returnsAssistantResponse() throws Exception {
        when(profileService.getProfileForUser(42L)).thenReturn(requesterProfile());
        when(profileService.getProfileForUser(84L)).thenReturn(candidateProfile());
        when(assistantService.explainMatch(eq(42L), anyString(), anyString(), anyInt(), anyString()))
                .thenReturn(new AssistantResponseDto(
                        AiRequestType.MATCH_EXPLAIN,
                        "Hai bạn cùng học OOP và có mục tiêu làm đồ án rất hợp nhau.",
                        true,
                        false,
                        LocalDateTime.now()
                ));

        mockMvc.perform(post("/matching/ai-explain")
                        .with(user(studentPrincipal()))
                        .with(csrf())
                        .param("candidateUserId", "84"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Hai bạn cùng học OOP và có mục tiêu làm đồ án rất hợp nhau."));
    }

    @Test
    void inviteCandidateToGroup_callsGroupServiceAndRedirects() throws Exception {
        mockMvc.perform(post("/matching/invite")
                        .with(user(studentPrincipal()))
                        .with(csrf())
                        .param("candidateUserId", "84")
                        .param("groupId", "10"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/matching"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(groupService).inviteMemberByUserId(10L, 42L, 84L);
    }

    @Test
    void createGroupAndInviteCandidate_createsGroupAndInvites() throws Exception {
        when(groupService.createGroup(eq(42L), any()))
                .thenReturn(new GroupSummaryDto(99L, "Nhóm OOP", "IT001", "Lập trình hướng đối tượng", 10, 1, 42L));

        mockMvc.perform(post("/matching/create-and-invite")
                        .with(user(studentPrincipal()))
                        .with(csrf())
                        .param("candidateUserId", "84")
                        .param("groupName", "Nhóm OOP")
                        .param("subjectCode", "IT001")
                        .param("subjectName", "Lập trình hướng đối tượng"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/matching"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(groupService).inviteMemberByUserId(99L, 42L, 84L);
    }

    @Test
    void getMatchingDetail_returnsCandidateDetailViewAndNoEmail() throws Exception {
        when(profileService.getProfileForUser(42L)).thenReturn(requesterProfile());
        when(profileService.getProfileForUser(84L)).thenReturn(candidateProfile());

        mockMvc.perform(get("/matching/84").with(user(studentPrincipal())))
                .andExpect(status().isOk())
                .andExpect(view().name("matching/detail"))
                .andExpect(model().attributeExists("match"))
                .andExpect(content().string(containsString("Ứng viên từ hồ sơ")))
                .andExpect(content().string(containsString("Lập trình hướng đối tượng")))
                .andExpect(content().string(not(containsString("candidate@studymate.test"))));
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
