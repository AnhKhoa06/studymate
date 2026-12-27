package com.studymate.group.controller;

import com.studymate.common.security.CurrentUser;
import com.studymate.group.dto.GroupTaskCreateRequest;
import com.studymate.group.dto.GroupTaskDto;
import com.studymate.group.dto.GroupTaskUpdateRequest;
import com.studymate.group.entity.TaskSourceType;
import com.studymate.group.service.GroupService;
import com.studymate.group.service.GroupTaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/groups/{groupId}/tasks")
@PreAuthorize("hasRole('STUDENT')")
public class GroupTaskController {

    private final GroupTaskService groupTaskService;

    public GroupTaskController(GroupTaskService groupTaskService) {
        this.groupTaskService = groupTaskService;
    }

    // --- Form endpoints cho trang /groups/{id} ---

    @PostMapping
    public String createTask(@PathVariable("groupId") Long groupId,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             @Valid @ModelAttribute("taskForm") GroupTaskCreateRequest form,
                             BindingResult bindingResult,
                             RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    bindingResult.getAllErrors().getFirst().getDefaultMessage());
            return "redirect:/groups/" + groupId + "#tasks";
        }
        try {
            groupTaskService.createTask(groupId, currentUser.getId(), form, TaskSourceType.MANUAL);
            redirectAttributes.addFlashAttribute("successMessage", "Đã thêm công việc mới.");
        } catch (GroupService.GroupRuleException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
        return "redirect:/groups/" + groupId + "#tasks";
    }

    @PostMapping("/{taskId}/update")
    public String updateTask(@PathVariable("groupId") Long groupId,
                             @PathVariable("taskId") Long taskId,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             @Valid @ModelAttribute GroupTaskUpdateRequest form,
                             BindingResult bindingResult,
                             RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    bindingResult.getAllErrors().getFirst().getDefaultMessage());
            return "redirect:/groups/" + groupId + "#tasks";
        }
        try {
            groupTaskService.updateTask(groupId, taskId, currentUser.getId(), form);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật công việc.");
        } catch (GroupService.GroupRuleException | GroupTaskService.TaskNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
        return "redirect:/groups/" + groupId + "#tasks";
    }

    @PostMapping("/{taskId}/toggle")
    public String toggleTask(@PathVariable("groupId") Long groupId,
                             @PathVariable("taskId") Long taskId,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            groupTaskService.toggleTask(groupId, taskId, currentUser.getId());
        } catch (GroupTaskService.TaskNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
        return "redirect:/groups/" + groupId + "#tasks";
    }

    @PostMapping("/{taskId}/delete")
    public String deleteTask(@PathVariable("groupId") Long groupId,
                             @PathVariable("taskId") Long taskId,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             RedirectAttributes redirectAttributes) {
        try {
            groupTaskService.deleteTask(groupId, taskId, currentUser.getId());
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa công việc.");
        } catch (GroupTaskService.TaskNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        } catch (GroupService.GroupNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
            return "redirect:/groups";
        }
        return "redirect:/groups/" + groupId + "#tasks";
    }

    // --- JSON API cho drawer checklist gon trong /chat ---

    @GetMapping("/api")
    @ResponseBody
    public ResponseEntity<?> listTasksApi(@PathVariable("groupId") Long groupId,
                                          @RequestParam(name = "pendingOnly", defaultValue = "false") boolean pendingOnly,
                                          @AuthenticationPrincipal CurrentUser currentUser) {
        try {
            List<GroupTaskDto> tasks = groupTaskService.getTasks(groupId, currentUser.getId(), pendingOnly);
            return ResponseEntity.ok(tasks);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (GroupService.GroupNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/api")
    @ResponseBody
    public ResponseEntity<?> createTaskApi(@PathVariable("groupId") Long groupId,
                                           @RequestBody GroupTaskCreateRequest request,
                                           @AuthenticationPrincipal CurrentUser currentUser) {
        try {
            GroupTaskDto created = groupTaskService.createTask(groupId, currentUser.getId(), request, TaskSourceType.MANUAL);
            return ResponseEntity.status(HttpStatus.CREATED).body(created);
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (GroupService.GroupNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
        } catch (GroupService.GroupRuleException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/api/{taskId}/toggle")
    @ResponseBody
    public ResponseEntity<?> toggleTaskApi(@PathVariable("groupId") Long groupId,
                                           @PathVariable("taskId") Long taskId,
                                           @AuthenticationPrincipal CurrentUser currentUser) {
        try {
            return ResponseEntity.ok(groupTaskService.toggleTask(groupId, taskId, currentUser.getId()));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (GroupService.GroupNotFoundException | GroupTaskService.TaskNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
        }
    }

    @DeleteMapping("/api/{taskId}")
    @ResponseBody
    public ResponseEntity<?> deleteTaskApi(@PathVariable("groupId") Long groupId,
                                           @PathVariable("taskId") Long taskId,
                                           @AuthenticationPrincipal CurrentUser currentUser) {
        try {
            groupTaskService.deleteTask(groupId, taskId, currentUser.getId());
            return ResponseEntity.ok(Map.of("deleted", true));
        } catch (AccessDeniedException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", ex.getMessage()));
        } catch (GroupService.GroupNotFoundException | GroupTaskService.TaskNotFoundException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", ex.getMessage()));
        }
    }
}
