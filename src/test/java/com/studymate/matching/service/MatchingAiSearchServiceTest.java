package com.studymate.matching.service;

import com.studymate.matching.dto.AiMatchSearchPlan;
import com.studymate.user.dto.AssistantResponseDto;
import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.AiRequestType;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.StudyGoal;
import com.studymate.user.service.AcademicCatalogService;
import com.studymate.user.service.AssistantService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MatchingAiSearchServiceTest {

    @Mock
    private AssistantService assistantService;

    @Mock
    private AcademicCatalogService academicCatalogService;

    @InjectMocks
    private MatchingAiSearchService matchingAiSearchService;

    @Test
    void interpretQuery_usesVietnameseFallbackWhenLlmUnavailable() {
        when(assistantService.runPrompt(eq(1L), eq(AiRequestType.STUDY_QA), anyString(), anyString(), any()))
                .thenReturn(new AssistantResponseDto(AiRequestType.STUDY_QA, "FALLBACK", true, false, LocalDateTime.now()));
        when(academicCatalogService.searchCatalogSubjects(any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(
                        new CatalogSubjectDto(1L, "Công nghệ thông tin", "IT001", "Lập trình hướng đối tượng")
                )));

        AiMatchSearchPlan plan = matchingAiSearchService.interpretQuery(
                1L,
                "Tìm bạn khoa CNTT học Lập trình hướng đối tượng, rảnh tối thứ 3 và thứ 5, mục tiêu ôn thi",
                List.of("Công nghệ thông tin", "Kinh tế")
        );

        assertThat(plan.faculty()).isEqualTo("Công nghệ thông tin");
        assertThat(plan.subject()).isEqualTo("Lập trình hướng đối tượng");
        assertThat(plan.preferredGoal()).isEqualTo(StudyGoal.EXAM_PREP);
        assertThat(plan.preferredDays()).containsExactly(2, 4);
        assertThat(plan.usedFallback()).isTrue();
    }

    @Test
    void calculateRelevanceBonus_rewardsMatchingGoalLevelAndDays() {
        AiMatchSearchPlan plan = new AiMatchSearchPlan(
                "Công nghệ thông tin",
                "IT001",
                StudyGoal.EXAM_PREP,
                AcademicLevel.INTERMEDIATE,
                List.of(2, 4),
                "summary",
                true,
                false
        );
        ProfileViewDto candidate = new ProfileViewDto(
                2L,
                "Nguyễn Văn A",
                "a@test.vn",
                Role.STUDENT,
                "Công nghệ thông tin",
                "D22",
                AcademicLevel.INTERMEDIATE,
                StudyGoal.EXAM_PREP,
                null,
                List.of(),
                List.of(new AvailabilitySlotDto(2, LocalTime.of(19, 0), LocalTime.of(21, 0))),
                null
        );

        int bonus = matchingAiSearchService.calculateRelevanceBonus(candidate, plan);
        assertThat(bonus).isEqualTo(15 + 10 + 8);
    }
}
