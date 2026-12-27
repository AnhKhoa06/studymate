package com.studymate.group.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.group.dto.GroupCreateRequest;
import com.studymate.group.dto.GroupDetailDto;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.dto.GroupTaskCreateRequest;
import com.studymate.group.dto.InviteMemberRequest;
import com.studymate.group.dto.SchedulePollCreateRequest;
import com.studymate.group.dto.SchedulePollOptionRequest;
import com.studymate.group.service.GroupPollService;
import com.studymate.group.service.GroupService;
import com.studymate.group.service.GroupTaskService;
import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.service.AcademicCatalogService;
import com.studymate.user.service.ProfileService;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/groups")
@PreAuthorize("hasRole('STUDENT')")
public class GroupController {

    private static final int PAGE_SIZE = 10;

    private final GroupService groupService;
    private final GroupTaskService groupTaskService;
    private final GroupPollService groupPollService;
    private final ProfileService profileService;
    private final AcademicCatalogService academicCatalogService;

    public GroupController(GroupService groupService,
                           GroupTaskService groupTaskService,
                           GroupPollService groupPollService,
                           ProfileService profileService,
                           AcademicCatalogService academicCatalogService) {
        this.groupService = groupService;
        this.groupTaskService = groupTaskService;
        this.groupPollService = groupPollService;
        this.profileService = profileService;
        this.academicCatalogService = academicCatalogService;
    }

    @GetMapping
    public String listGroups(@AuthenticationPrincipal CurrentUser currentUser,
                             @RequestParam(name = "page", defaultValue = "0") int page,
                             @RequestParam(name = "invPage", defaultValue = "0") int invPage,
                             Model model) {
        if (!model.containsAttribute("createGroupForm")) {
            model.addAttribute("createGroupForm", new GroupCreateRequest());
        }
        populateListModel(model, currentUser.getId(), page, invPage);
        return "group/list";
    }

    @PostMapping
    public String createGroup(@AuthenticationPrincipal CurrentUser currentUser,
                              @Valid @ModelAttribute("createGroupForm") GroupCreateRequest form,
                              BindingResult bindingResult,
                              Model model,
                              RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            populateListModel(model, currentUser.getId(), 0, 0);
            return "group/list";
        }
        GroupSummaryDto created = groupService.createGroup(currentUser.getId(), form);
        redirectAttributes.addFlashAttribute("successMessage", "Đã tạo nhóm \"" + created.name() + "\" thành công.");
        return "redirect:/groups/" + created.id();
    }

    @GetMapping("/{id}")
    public String viewGroupDetail(@PathVariable("id") Long id,
                                  @RequestParam(name = "pendingOnly", defaultValue = "false") boolean pendingOnly,
                                  @AuthenticationPrincipal CurrentUser currentUser,
                                  Model model,
                                  RedirectAttributes redirectAttributes) {
        try {
            GroupDetailDto group = groupService.getGroupDetail(id, currentUser.getId());
            populateDetailModel(model, group, currentUser.getId(), pendingOnly);
            return "group/detail";
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
    }

    @PostMapping("/{id}/invite")
    public String inviteMember(@PathVariable("id") Long id,
                               @AuthenticationPrincipal CurrentUser currentUser,
                               @Valid @ModelAttribute("inviteForm") InviteMemberRequest form,
                               BindingResult bindingResult,
                               Model model,
                               RedirectAttributes redirectAttributes) {
        if (!bindingResult.hasErrors()) {
            try {
                groupService.inviteMember(id, currentUser.getId(), form.getEmail());
                redirectAttributes.addFlashAttribute("successMessage", "Đã gửi lời mời tới " + form.getEmail().trim() + ".");
                return "redirect:/groups/" + id;
            } catch (GroupService.GroupRuleException ex) {
                bindingResult.rejectValue("email", "invite.error", ex.getMessage());
            } catch (GroupService.GroupNotFoundException ex) {
                redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
                return "redirect:/groups";
            }
        }
        GroupDetailDto group = groupService.getGroupDetail(id, currentUser.getId());
        populateDetailModel(model, group, currentUser.getId(), false);
        return "group/detail";
    }

    @PostMapping("/{id}/remove-member")
    public String removeMember(@PathVariable("id") Long id,
                               @RequestParam("userId") Long targetUserId,
                               @AuthenticationPrincipal CurrentUser currentUser,
                               RedirectAttributes redirectAttributes) {
        try {
            groupService.removeMember(id, currentUser.getId(), targetUserId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa thành viên khỏi nhóm.");
        } catch (GroupService.GroupRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
        return "redirect:/groups/" + id;
    }

    @PostMapping("/{id}/leave")
    public String leaveGroup(@PathVariable("id") Long id,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            groupService.leaveGroup(id, currentUser.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Bạn đã rời khỏi nhóm.");
            return "redirect:/groups";
        } catch (GroupService.GroupRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups/" + id;
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
    }

    @PostMapping("/{id}/delete")
    public String deleteGroup(@PathVariable("id") Long id,
                              @AuthenticationPrincipal CurrentUser currentUser,
                              RedirectAttributes redirectAttributes) {
        try {
            groupService.deleteGroup(id, currentUser.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa nhóm học tập.");
            return "redirect:/groups";
        } catch (GroupService.GroupRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups/" + id;
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
    }

    @PostMapping("/{id}/max-members")
    public String updateMaxMembers(@PathVariable("id") Long id,
                                   @RequestParam("maxMembers") int maxMembers,
                                   @RequestParam(name = "redirectTo", defaultValue = "list") String redirectTo,
                                   @AuthenticationPrincipal CurrentUser currentUser,
                                   RedirectAttributes redirectAttributes) {
        try {
            groupService.updateMaxMembers(id, currentUser.getId(), maxMembers);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã cập nhật số lượng thành viên tối đa thành " + maxMembers + ".");
        } catch (GroupService.GroupRuleException | GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        if ("detail".equals(redirectTo)) {
            return "redirect:/groups/" + id;
        }
        return "redirect:/groups";
    }

    @PostMapping("/invitations/{invitationId}/accept")
    public String acceptInvitation(@PathVariable("invitationId") Long invitationId,
                                   @AuthenticationPrincipal CurrentUser currentUser,
                                   RedirectAttributes redirectAttributes) {
        try {
            groupService.acceptInvitation(invitationId, currentUser.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Bạn đã tham gia nhóm thành công.");
        } catch (GroupService.GroupRuleException | GroupService.InvitationNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/groups";
    }

    @PostMapping("/invitations/{invitationId}/decline")
    public String declineInvitation(@PathVariable("invitationId") Long invitationId,
                                    @AuthenticationPrincipal CurrentUser currentUser,
                                    RedirectAttributes redirectAttributes) {
        try {
            groupService.declineInvitation(invitationId, currentUser.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Đã từ chối lời mời.");
        } catch (GroupService.GroupRuleException | GroupService.InvitationNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/groups";
    }

    private void populateDetailModel(Model model, GroupDetailDto group, Long viewerUserId, boolean pendingOnly) {
        model.addAttribute("group", group);
        model.addAttribute("tasks", groupTaskService.getTasks(group.id(), viewerUserId, pendingOnly));
        model.addAttribute("pendingOnly", pendingOnly);
        model.addAttribute("pendingTaskCount", groupTaskService.countPendingTasks(group.id()));
        model.addAttribute("polls", groupPollService.getPolls(group.id(), viewerUserId));
        if (!model.containsAttribute("inviteForm")) {
            model.addAttribute("inviteForm", new InviteMemberRequest());
        }
        if (!model.containsAttribute("taskForm")) {
            model.addAttribute("taskForm", new GroupTaskCreateRequest());
        }
        if (!model.containsAttribute("pollForm")) {
            SchedulePollCreateRequest pollForm = new SchedulePollCreateRequest();
            for (int i = 0; i < 4; i++) {
                pollForm.getOptions().add(new SchedulePollOptionRequest());
            }
            model.addAttribute("pollForm", pollForm);
        }
    }

    private void populateListModel(Model model, Long userId, int page, int invPage) {
        Pageable groupPageable = PageRequest.of(Math.max(0, page), PAGE_SIZE);
        Pageable invPageable = PageRequest.of(Math.max(0, invPage), PAGE_SIZE);
        String studentFaculty = profileService.getProfileForUser(userId).faculty();
        java.util.List<CatalogSubjectDto> facultySubjects = academicCatalogService.getSubjectsByFacultyName(studentFaculty);

        model.addAttribute("groupsPage", groupService.getMyGroups(userId, groupPageable));
        model.addAttribute("invitationsPage", groupService.getMyPendingInvitations(userId, invPageable));
        model.addAttribute("currentUserId", userId);
        model.addAttribute("studentFaculty", studentFaculty);
        model.addAttribute("facultySubjects", facultySubjects);
    }
}
