package com.studymate.matching.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.group.dto.GroupCreateRequest;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import com.studymate.matching.dto.AiMatchSearchPlan;
import com.studymate.matching.dto.MatchResultDto;
import com.studymate.matching.service.MatchService;
import com.studymate.matching.service.MatchingAiSearchService;
import com.studymate.user.dto.AssistantResponseDto;
import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.service.AcademicCatalogService;
import com.studymate.user.service.AssistantService;
import com.studymate.user.service.ProfileService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/matching")
@PreAuthorize("hasRole('STUDENT')")
public class MatchingController {

    private static final int PAGE_SIZE = 5;

    private final ProfileService profileService;
    private final MatchService matchService;
    private final AcademicCatalogService academicCatalogService;
    private final MatchingAiSearchService matchingAiSearchService;
    private final AssistantService assistantService;
    private final GroupService groupService;

    public MatchingController(ProfileService profileService,
                              MatchService matchService,
                              AcademicCatalogService academicCatalogService,
                              MatchingAiSearchService matchingAiSearchService,
                              AssistantService assistantService,
                              GroupService groupService) {
        this.profileService = profileService;
        this.matchService = matchService;
        this.academicCatalogService = academicCatalogService;
        this.matchingAiSearchService = matchingAiSearchService;
        this.assistantService = assistantService;
        this.groupService = groupService;
    }

    @GetMapping
    public String findStudyPartners(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam(defaultValue = "") String faculty,
            @RequestParam(defaultValue = "") String subject,
            @RequestParam(defaultValue = "") String aiQuery,
            @RequestParam(defaultValue = "false") boolean useMyProfile,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        Long currentUserId = requireCurrentUserId(currentUser);
        ProfileViewDto requester = profileService.getProfileForUser(currentUserId);
        List<String> faculties = safeList(academicCatalogService.getAllFacultyNames());

        String facultyFilter = faculty.trim();
        String subjectFilter = subject.trim();
        String cleanAiQuery = aiQuery.trim();
        AiMatchSearchPlan aiPlan = null;

        if (!cleanAiQuery.isEmpty()) {
            aiPlan = matchingAiSearchService.interpretQuery(currentUserId, cleanAiQuery, faculties);
            if (facultyFilter.isEmpty() && aiPlan.faculty() != null) {
                facultyFilter = aiPlan.faculty();
            }
            if (subjectFilter.isEmpty() && aiPlan.subject() != null) {
                subjectFilter = aiPlan.subject();
            }
        } else if (useMyProfile && requester != null) {
            if (facultyFilter.isEmpty() && requester.faculty() != null) {
                facultyFilter = requester.faculty().trim();
            }
            if (subjectFilter.isEmpty() && requester.subjects() != null && !requester.subjects().isEmpty()) {
                var firstSub = requester.subjects().get(0);
                subjectFilter = firstSub.getSubjectCode() != null && !firstSub.getSubjectCode().isBlank()
                        ? firstSub.getSubjectCode().trim()
                        : (firstSub.getSubjectName() != null ? firstSub.getSubjectName().trim() : "");
            }
        }

        List<CatalogSubjectDto> facultySubjects = facultyFilter.isEmpty()
                ? safePageContent(academicCatalogService.searchCatalogSubjects(null, null, PageRequest.of(0, 100)))
                : safeList(academicCatalogService.getSubjectsByFacultyName(facultyFilter));

        List<ProfileViewDto> candidates = safeList(
                profileService.searchCandidateProfiles(currentUserId, facultyFilter, subjectFilter)
        );
        final AiMatchSearchPlan activePlan = aiPlan;
        List<MatchResultDto> matches = candidates.stream()
                .map(candidate -> new ScoredCandidate(
                        matchService.calculateMatch(requester, candidate),
                        matchingAiSearchService.calculateRelevanceBonus(candidate, activePlan)
                ))
                .sorted(Comparator.comparingInt((ScoredCandidate sc) -> sc.result().score() + sc.bonus()).reversed()
                        .thenComparing(Comparator.comparingInt((ScoredCandidate sc) -> sc.result().score()).reversed())
                        .thenComparing(sc -> sc.result().fullName()))
                .map(ScoredCandidate::result)
                .toList();

        Page<MatchResultDto> resultsPage = pageResults(matches, page);
        List<GroupSummaryDto> leaderGroups = loadLeaderGroups(currentUserId);

        model.addAttribute("resultsPage", resultsPage);
        model.addAttribute("faculty", facultyFilter);
        model.addAttribute("subject", subjectFilter);
        model.addAttribute("aiQuery", cleanAiQuery);
        model.addAttribute("aiPlan", aiPlan);
        model.addAttribute("faculties", faculties);
        model.addAttribute("facultySubjects", facultySubjects);
        model.addAttribute("leaderGroups", leaderGroups);
        model.addAttribute("requesterFaculty", requester != null ? requester.faculty() : null);
        model.addAttribute("requesterSubjects", requester != null && requester.subjects() != null ? requester.subjects() : List.of());
        return "matching/list";
    }

    @GetMapping("/{candidateUserId}")
    public String viewCandidateDetail(
            @AuthenticationPrincipal CurrentUser currentUser,
            @PathVariable Long candidateUserId,
            @RequestParam(defaultValue = "") String faculty,
            @RequestParam(defaultValue = "") String subject,
            @RequestParam(defaultValue = "") String aiQuery,
            @RequestParam(defaultValue = "0") int page,
            Model model,
            RedirectAttributes redirectAttributes) {
        Long currentUserId = requireCurrentUserId(currentUser);
        if (candidateUserId == null || candidateUserId.equals(currentUserId)) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể xem chi tiết hồ sơ này.");
            return "redirect:/matching";
        }
        try {
            ProfileViewDto requester = profileService.getProfileForUser(currentUserId);
            ProfileViewDto candidate = profileService.getProfileForUser(candidateUserId);
            MatchResultDto match = matchService.calculateMatch(requester, candidate);
            List<GroupSummaryDto> leaderGroups = loadLeaderGroups(currentUserId);

            String facultyFilter = faculty.trim();
            String subjectFilter = subject.trim();
            String[] resolvedSubject = resolvePrefillSubject(subjectFilter, facultyFilter, candidate);
            String catalogFaculty = !facultyFilter.isEmpty()
                    ? facultyFilter
                    : (candidate.faculty() != null ? candidate.faculty() : "");
            List<CatalogSubjectDto> catalogSubjects = !catalogFaculty.isEmpty()
                    ? safeList(academicCatalogService.getSubjectsByFacultyName(catalogFaculty))
                    : safePageContent(academicCatalogService.searchCatalogSubjects(null, null, PageRequest.of(0, 100)));

            model.addAttribute("match", match);
            model.addAttribute("leaderGroups", leaderGroups);
            model.addAttribute("faculty", facultyFilter);
            model.addAttribute("subject", subjectFilter);
            model.addAttribute("prefillSubjectCode", resolvedSubject[0]);
            model.addAttribute("prefillSubjectName", resolvedSubject[1]);
            model.addAttribute("catalogSubjects", catalogSubjects);
            model.addAttribute("aiQuery", aiQuery.trim());
            model.addAttribute("page", Math.max(page, 0));
            return "matching/detail";
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không tìm thấy hồ sơ bạn học.");
            return "redirect:/matching";
        }
    }

    @GetMapping("/subjects")
    @ResponseBody
    public List<CatalogSubjectDto> getSubjectsByFaculty(@RequestParam(defaultValue = "") String faculty) {
        if (faculty == null || faculty.isBlank()) {
            return safePageContent(academicCatalogService
                    .searchCatalogSubjects(null, null, PageRequest.of(0, 100)));
        }
        return safeList(academicCatalogService.getSubjectsByFacultyName(faculty.trim()));
    }

    @PostMapping("/ai-explain")
    @ResponseBody
    public ResponseEntity<?> explainMatchWithAi(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long candidateUserId) {
        Long currentUserId = requireCurrentUserId(currentUser);
        if (candidateUserId == null || candidateUserId.equals(currentUserId)) {
            return ResponseEntity.badRequest().body(Map.of("message", "Không thể phân tích hồ sơ này."));
        }
        ProfileViewDto requester = profileService.getProfileForUser(currentUserId);
        ProfileViewDto candidate = profileService.getProfileForUser(candidateUserId);
        MatchResultDto result = matchService.calculateMatch(requester, candidate);
        String criteriaSummary = result.criteria().stream()
                .map(c -> c.criterion() + " (" + c.score() + "/" + c.maxScore() + "): " + c.explanation())
                .collect(Collectors.joining("; "));

        AssistantResponseDto response = assistantService.explainMatch(
                currentUserId,
                requester.fullName(),
                candidate.fullName(),
                result.score(),
                criteriaSummary
        );
        return ResponseEntity.ok(response);
    }

    @PostMapping("/invite")
    public String inviteCandidateToGroup(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long candidateUserId,
            @RequestParam Long groupId,
            @RequestParam(defaultValue = "") String faculty,
            @RequestParam(defaultValue = "") String subject,
            @RequestParam(defaultValue = "") String aiQuery,
            @RequestParam(defaultValue = "0") int page,
            RedirectAttributes redirectAttributes) {
        Long currentUserId = requireCurrentUserId(currentUser);
        try {
            groupService.inviteMemberByUserId(groupId, currentUserId, candidateUserId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã gửi lời mời vào nhóm thành công. Bạn học sẽ nhận được thông báo ngay.");
        } catch (GroupService.GroupRuleException | GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        addFilterRedirectParams(redirectAttributes, faculty, subject, aiQuery, page);
        return "redirect:/matching";
    }

    @PostMapping("/create-and-invite")
    public String createGroupAndInviteCandidate(
            @AuthenticationPrincipal CurrentUser currentUser,
            @RequestParam Long candidateUserId,
            @RequestParam String groupName,
            @RequestParam String subjectCode,
            @RequestParam String subjectName,
            @RequestParam(defaultValue = "") String faculty,
            @RequestParam(defaultValue = "") String subject,
            @RequestParam(defaultValue = "") String aiQuery,
            @RequestParam(defaultValue = "0") int page,
            RedirectAttributes redirectAttributes) {
        Long currentUserId = requireCurrentUserId(currentUser);
        try {
            GroupCreateRequest createRequest = new GroupCreateRequest(
                    groupName != null ? groupName.trim() : "",
                    subjectCode != null ? subjectCode.trim() : "",
                    subjectName != null ? subjectName.trim() : "",
                    10,
                    null
            );
            if (createRequest.getName().isBlank()
                    || createRequest.getSubjectCode().isBlank()
                    || createRequest.getSubjectName().isBlank()) {
                throw new GroupService.GroupRuleException("Vui lòng nhập đầy đủ tên nhóm, mã môn và tên môn.");
            }
            GroupSummaryDto created = groupService.createGroup(currentUserId, createRequest);
            groupService.inviteMemberByUserId(created.id(), currentUserId, candidateUserId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã tạo nhóm \"" + created.name() + "\" và gửi lời mời cho bạn học.");
        } catch (GroupService.GroupRuleException | GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        addFilterRedirectParams(redirectAttributes, faculty, subject, aiQuery, page);
        return "redirect:/matching";
    }

    private String[] resolvePrefillSubject(String subjectFilter, String facultyFilter, ProfileViewDto candidate) {
        if (subjectFilter == null || subjectFilter.isBlank()) {
            return new String[]{"", ""};
        }
        String needle = subjectFilter.trim();
        if (candidate != null && candidate.subjects() != null) {
            for (var sub : candidate.subjects()) {
                if (sub == null) continue;
                String code = sub.getSubjectCode() != null ? sub.getSubjectCode().trim() : "";
                String name = sub.getSubjectName() != null ? sub.getSubjectName().trim() : "";
                if (needle.equalsIgnoreCase(code) || needle.equalsIgnoreCase(name)) {
                    return new String[]{code, name};
                }
            }
        }
        List<CatalogSubjectDto> catalogMatches = safePageContent(academicCatalogService
                .searchCatalogSubjects(facultyFilter.isEmpty() ? null : facultyFilter, needle, PageRequest.of(0, 10)));
        for (CatalogSubjectDto dto : catalogMatches) {
            String code = dto.subjectCode() != null ? dto.subjectCode().trim() : "";
            String name = dto.subjectName() != null ? dto.subjectName().trim() : "";
            if (needle.equalsIgnoreCase(code) || needle.equalsIgnoreCase(name)) {
                return new String[]{code, name};
            }
        }
        return new String[]{needle, ""};
    }

    private Long requireCurrentUserId(CurrentUser currentUser) {
        if (currentUser == null || currentUser.getId() == null) {
            throw new AccessDeniedException("Không xác định được tài khoản hiện tại");
        }
        return currentUser.getId();
    }

    private List<GroupSummaryDto> loadLeaderGroups(Long userId) {
        Page<GroupSummaryDto> page = groupService.getMyGroups(userId, PageRequest.of(0, 50));
        if (page == null || page.getContent() == null) {
            return List.of();
        }
        return page.getContent().stream()
                .filter(g -> g != null && userId.equals(g.leaderId()))
                .toList();
    }

    private void addFilterRedirectParams(RedirectAttributes redirectAttributes,
                                         String faculty,
                                         String subject,
                                         String aiQuery,
                                         int page) {
        if (faculty != null && !faculty.isBlank()) {
            redirectAttributes.addAttribute("faculty", faculty.trim());
        }
        if (subject != null && !subject.isBlank()) {
            redirectAttributes.addAttribute("subject", subject.trim());
        }
        if (aiQuery != null && !aiQuery.isBlank()) {
            redirectAttributes.addAttribute("aiQuery", aiQuery.trim());
        }
        if (page > 0) {
            redirectAttributes.addAttribute("page", page);
        }
    }

    private <T> List<T> safeList(List<T> list) {
        return list != null ? list : List.of();
    }

    private <T> List<T> safePageContent(Page<T> page) {
        return page != null && page.getContent() != null ? page.getContent() : List.of();
    }

    private Page<MatchResultDto> pageResults(List<MatchResultDto> matches, int requestedPage) {
        int totalPages = (matches.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = totalPages == 0 ? 0 : Math.min(Math.max(requestedPage, 0), totalPages - 1);
        PageRequest pageable = PageRequest.of(page, PAGE_SIZE);
        int start = (int) pageable.getOffset();
        int end = Math.min(start + PAGE_SIZE, matches.size());
        return new PageImpl<>(matches.subList(start, end), pageable, matches.size());
    }

    private record ScoredCandidate(MatchResultDto result, int bonus) {
    }
}
