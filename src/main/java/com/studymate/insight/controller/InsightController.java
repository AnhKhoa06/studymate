package com.studymate.insight.controller;

import com.studymate.common.security.SecurityUtils;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import com.studymate.insight.dto.RoomSuggestionRequest;
import com.studymate.insight.dto.RoomSuggestionResultDto;
import com.studymate.insight.dto.WeeklyScheduleDto;
import com.studymate.insight.service.RoomSuggestionService;
import com.studymate.insight.service.WeeklyScheduleService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@Controller
@RequestMapping("/insight")
@PreAuthorize("hasRole('STUDENT')")
public class InsightController {

    private final WeeklyScheduleService weeklyScheduleService;
    private final RoomSuggestionService roomSuggestionService;
    private final GroupService groupService;
    private final Validator validator;

    public InsightController(
            WeeklyScheduleService weeklyScheduleService,
            RoomSuggestionService roomSuggestionService,
            GroupService groupService,
            Validator validator) {
        this.weeklyScheduleService = weeklyScheduleService;
        this.roomSuggestionService = roomSuggestionService;
        this.groupService = groupService;
        this.validator = validator;
    }

    @GetMapping
    public String viewInsight(
            @RequestParam(name = "week", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekDate,
            @RequestParam(name = "suggest", required = false) String suggestFlag,
            @ModelAttribute("suggestionForm") RoomSuggestionRequest suggestionForm,
            BindingResult bindingResult,
            Model model) {
        Long currentUserId = SecurityUtils.getCurrentUserId()
                .orElseThrow(() -> new AccessDeniedException("Vui lòng đăng nhập để truy cập trang này"));

        if (suggestionForm.getDate() == null) {
            suggestionForm.setDate(LocalDate.now());
        }

        WeeklyScheduleDto weeklySchedule = weeklyScheduleService.getWeeklySchedule(currentUserId, weekDate);
        List<GroupSummaryDto> myGroups = groupService.getMyGroups(currentUserId, PageRequest.of(0, 50)).getContent();

        model.addAttribute("weeklySchedule", weeklySchedule);
        model.addAttribute("myGroups", myGroups);

        boolean shouldEvaluateSuggestion = suggestionForm.getGroupId() != null || "1".equals(suggestFlag);
        if (shouldEvaluateSuggestion) {
            Set<ConstraintViolation<RoomSuggestionRequest>> violations = validator.validate(suggestionForm);
            for (ConstraintViolation<RoomSuggestionRequest> violation : violations) {
                bindingResult.rejectValue(
                        violation.getPropertyPath().toString(),
                        "validation.error",
                        violation.getMessage()
                );
            }

            if (!bindingResult.hasErrors()) {
                try {
                    RoomSuggestionResultDto suggestionResult =
                            roomSuggestionService.suggestRooms(currentUserId, suggestionForm);
                    model.addAttribute("suggestionResult", suggestionResult);
                } catch (IllegalArgumentException | GroupService.GroupNotFoundException ex) {
                    model.addAttribute("suggestionError", ex.getMessage());
                }
            }
        }

        return "insight/index";
    }
}
