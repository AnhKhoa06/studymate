package com.studymate.matching.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.matching.dto.MatchResultDto;
import com.studymate.matching.service.MatchService;
import com.studymate.user.dto.AvailabilitySlotDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.dto.SubjectDto;
import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.Role;
import com.studymate.user.entity.StudyGoal;
import com.studymate.user.service.ProfileService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Controller
@RequestMapping("/matching")
@PreAuthorize("hasRole('STUDENT')")
public class MatchingController {

    private static final int PAGE_SIZE = 5;

    private static final List<ProfileViewDto> MOCK_CANDIDATES = List.of(
            mockProfile(91001L, "Nguyễn Minh Anh", "Công nghệ thông tin", "D22CQCN01",
                    AcademicLevel.INTERMEDIATE, StudyGoal.PROJECT,
                    List.of(new SubjectDto("INT1434", "Phát triển phần mềm hướng đối tượng"),
                            new SubjectDto("INT1359", "Cơ sở dữ liệu")),
                    List.of(slot(1, "08:00", "11:00"), slot(3, "14:00", "17:00"))),
            mockProfile(91002L, "Trần Hoàng Nam", "Công nghệ thông tin", "D22CQCN02",
                    AcademicLevel.ADVANCED, StudyGoal.PROJECT,
                    List.of(new SubjectDto("INT1434", "Phát triển phần mềm hướng đối tượng"),
                            new SubjectDto("INT1313", "Mạng máy tính")),
                    List.of(slot(1, "09:00", "12:00"), slot(4, "13:00", "16:00"))),
            mockProfile(91003L, "Lê Thu Hà", "Toán - Tin", "D21TTH01",
                    AcademicLevel.BEGINNER, StudyGoal.EXAM_PREP,
                    List.of(new SubjectDto("MAT1201", "Toán rời rạc"),
                            new SubjectDto("INT1359", "Cơ sở dữ liệu")),
                    List.of(slot(2, "08:00", "11:00"), slot(5, "14:00", "17:00"))),
            mockProfile(91004L, "Phạm Quốc Bảo", "Công nghệ thông tin", "D21CQCN03",
                    AcademicLevel.ADVANCED, StudyGoal.RESEARCH,
                    List.of(new SubjectDto("INT1434", "Phát triển phần mềm hướng đối tượng"),
                            new SubjectDto("INT1407", "Trí tuệ nhân tạo")),
                    List.of(slot(1, "08:00", "10:00"), slot(3, "14:00", "18:00"))),
            mockProfile(91005L, "Đỗ Khánh Linh", "Kỹ thuật phần mềm", "D22KTPM01",
                    AcademicLevel.INTERMEDIATE, StudyGoal.HOMEWORK,
                    List.of(new SubjectDto("INT1359", "Cơ sở dữ liệu"),
                            new SubjectDto("INT1434", "Phát triển phần mềm hướng đối tượng")),
                    List.of(slot(2, "09:00", "12:00"), slot(4, "14:00", "17:00"))),
            mockProfile(91006L, "Vũ Đức Minh", "Toán - Tin", "D22TTH02",
                    AcademicLevel.INTERMEDIATE, StudyGoal.SKILL_UP,
                    List.of(new SubjectDto("MAT1201", "Toán rời rạc"),
                            new SubjectDto("INT1407", "Trí tuệ nhân tạo")),
                    List.of(slot(1, "13:00", "16:00"), slot(5, "08:00", "11:00")))
    );

    private final ProfileService profileService;
    private final MatchService matchService;

    public MatchingController(ProfileService profileService, MatchService matchService) {
        this.profileService = profileService;
        this.matchService = matchService;
    }

    @GetMapping
    public String findStudyPartners(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(defaultValue = "") String faculty,
            @RequestParam(defaultValue = "") String subject,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new AccessDeniedException("Không xác định được tài khoản hiện tại");
        }

        String facultyFilter = faculty.trim();
        String subjectFilter = subject.trim();
        ProfileViewDto requester = profileService.getProfileForUser(currentUser.getId());
        List<ProfileViewDto> candidates = filterCandidates(facultyFilter, subjectFilter);
        List<MatchResultDto> matches = candidates.stream()
                .map(candidate -> matchService.calculateMatch(requester, candidate))
                .sorted(Comparator.comparingInt((MatchResultDto result) -> result.score()).reversed()
                        .thenComparing(result -> result.fullName()))
                .toList();

        Page<MatchResultDto> resultsPage = pageResults(matches, page);
        model.addAttribute("resultsPage", resultsPage);
        model.addAttribute("facultyOptions", facultyOptions());
        model.addAttribute("faculty", facultyFilter);
        model.addAttribute("subject", subjectFilter);
        return "matching/index";
    }

    private Page<MatchResultDto> pageResults(List<MatchResultDto> matches, int requestedPage) {
        // TODO: Thay API phân trang khi Khoa xong
        int totalPages = (matches.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = totalPages == 0 ? 0 : Math.min(Math.max(requestedPage, 0), totalPages - 1);
        PageRequest pageable = PageRequest.of(page, PAGE_SIZE);
        int start = (int) pageable.getOffset();
        int end = Math.min(start + PAGE_SIZE, matches.size());
        return new PageImpl<>(matches.subList(start, end), pageable, matches.size());
    }

    private List<ProfileViewDto> filterCandidates(String faculty, String subject) {
        return MOCK_CANDIDATES.stream()
                .filter(candidate -> matches(candidate.faculty(), faculty))
                .filter(candidate -> subjectMatches(candidate, subject))
                .toList();
    }

    private boolean subjectMatches(ProfileViewDto candidate, String subjectFilter) {
        if (subjectFilter.isBlank()) {
            return true;
        }
        String query = subjectFilter.toLowerCase(Locale.ROOT);
        return candidate.subjects().stream().anyMatch(candidateSubject ->
                contains(candidateSubject.getSubjectCode(), query)
                        || contains(candidateSubject.getSubjectName(), query));
    }

    private boolean matches(String value, String filter) {
        return filter.isBlank() || contains(value, filter.toLowerCase(Locale.ROOT));
    }

    private boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private List<String> facultyOptions() {
        return MOCK_CANDIDATES.stream()
                .map(candidate -> candidate.faculty())
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
    }

    private static ProfileViewDto mockProfile(
            Long userId,
            String fullName,
            String faculty,
            String className,
            AcademicLevel academicLevel,
            StudyGoal studyGoal,
            List<SubjectDto> subjects,
            List<AvailabilitySlotDto> availabilitySlots) {
        return new ProfileViewDto(
                userId,
                fullName,
                "demo-" + userId + "@example.invalid",
                Role.STUDENT,
                faculty,
                className,
                academicLevel,
                studyGoal,
                null,
                subjects,
                availabilitySlots,
                null
        );
    }

    private static AvailabilitySlotDto slot(int dayOfWeek, String startTime, String endTime) {
        return new AvailabilitySlotDto(
                dayOfWeek,
                LocalTime.parse(startTime),
                LocalTime.parse(endTime)
        );
    }
}
