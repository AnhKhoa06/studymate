package com.studymate.group.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.group.dto.SchedulePollCreateRequest;
import com.studymate.group.dto.SchedulePollOptionDto;
import com.studymate.group.service.GroupPollService;
import com.studymate.group.service.GroupService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
@RequestMapping("/groups/{groupId}/polls")
@PreAuthorize("hasRole('STUDENT')")
public class GroupPollController {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private final GroupPollService groupPollService;

    public GroupPollController(GroupPollService groupPollService) {
        this.groupPollService = groupPollService;
    }

    @PostMapping
    public String createPoll(@PathVariable("groupId") Long groupId,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             @ModelAttribute("pollForm") SchedulePollCreateRequest form,
                             RedirectAttributes redirectAttributes) {
        try {
            groupPollService.createPoll(groupId, currentUser.getId(), form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã tạo bình chọn lịch họp mới.");
        } catch (GroupService.GroupRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
        return "redirect:/groups/" + groupId + "#polls";
    }

    @PostMapping("/{pollId}/vote")
    public String votePoll(@PathVariable("groupId") Long groupId,
                           @PathVariable("pollId") Long pollId,
                           @RequestParam(name = "optionIds", required = false) List<Long> optionIds,
                           @AuthenticationPrincipal CurrentUser currentUser,
                           RedirectAttributes redirectAttributes) {
        try {
            groupPollService.submitVotes(groupId, pollId, currentUser.getId(), optionIds);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật bình chọn của bạn.");
        } catch (GroupService.GroupRuleException | GroupPollService.PollNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
        return "redirect:/groups/" + groupId + "#polls";
    }

    @PostMapping("/{pollId}/finalize")
    public String finalizePoll(@PathVariable("groupId") Long groupId,
                               @PathVariable("pollId") Long pollId,
                               @RequestParam("optionId") Long optionId,
                               @AuthenticationPrincipal CurrentUser currentUser,
                               RedirectAttributes redirectAttributes) {
        try {
            SchedulePollOptionDto chosen = groupPollService.finalizePoll(groupId, pollId, currentUser.getId(), optionId);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã chốt lịch họp! Thông tin đã được điền sẵn để bạn đặt phòng.");
            redirectAttributes.addAttribute("groupId", groupId);
            redirectAttributes.addAttribute("date", chosen.meetingDate().toString());
            redirectAttributes.addAttribute("startTime", chosen.startTime().format(TIME_FMT));
            redirectAttributes.addAttribute("endTime", chosen.endTime().format(TIME_FMT));
            return "redirect:/bookings";
        } catch (GroupService.GroupRuleException | GroupPollService.PollNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups/" + groupId + "#polls";
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
    }
}
