package com.studymate.matching.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.matching.dto.MatchResultDto;
import com.studymate.matching.service.MatchService;
import com.studymate.user.dto.ProfileViewDto;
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

import java.util.Comparator;
import java.util.List;

@Controller
@RequestMapping("/matching")
@PreAuthorize("hasRole('STUDENT')")
public class MatchingController {

    private static final int PAGE_SIZE = 5;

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
        List<ProfileViewDto> candidates =
                profileService.searchCandidateProfiles(currentUser.getId(), facultyFilter, subjectFilter);
        List<MatchResultDto> matches = candidates.stream()
                .map(candidate -> matchService.calculateMatch(requester, candidate))
                .sorted(Comparator.comparingInt((MatchResultDto result) -> result.score()).reversed()
                        .thenComparing(result -> result.fullName()))
                .toList();

        Page<MatchResultDto> resultsPage = pageResults(matches, page);
        model.addAttribute("resultsPage", resultsPage);
        model.addAttribute("faculty", facultyFilter);
        model.addAttribute("subject", subjectFilter);
        return "matching/index";
    }

    private Page<MatchResultDto> pageResults(List<MatchResultDto> matches, int requestedPage) {
        int totalPages = (matches.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = totalPages == 0 ? 0 : Math.min(Math.max(requestedPage, 0), totalPages - 1);
        PageRequest pageable = PageRequest.of(page, PAGE_SIZE);
        int start = (int) pageable.getOffset();
        int end = Math.min(start + PAGE_SIZE, matches.size());
        return new PageImpl<>(matches.subList(start, end), pageable, matches.size());
    }
}
