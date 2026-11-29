package com.studymate.chat.controller;

import com.studymate.chat.dto.NotificationDto;
import com.studymate.chat.service.NotificationService;
import com.studymate.common.security.CurrentUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/notifications")
@PreAuthorize("isAuthenticated()")
public class NotificationController {

    private static final int PAGE_SIZE = 15;

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public String viewNotifications(@AuthenticationPrincipal CurrentUser currentUser,
                                    @RequestParam(name = "filter", defaultValue = "all") String filter,
                                    @RequestParam(name = "page", defaultValue = "0") int page,
                                    Model model) {
        boolean unreadOnly = "unread".equalsIgnoreCase(filter);
        Pageable pageable = PageRequest.of(Math.max(0, page), PAGE_SIZE);
        Page<NotificationDto> notificationsPage = notificationService.getNotifications(
                currentUser.getId(), unreadOnly, pageable);

        model.addAttribute("notificationsPage", notificationsPage);
        model.addAttribute("unreadCount", notificationService.countUnread(currentUser.getId()));
        model.addAttribute("selectedFilter", unreadOnly ? "unread" : "all");
        return "chat/notifications";
    }

    @PostMapping("/{id}/read")
    public String markAsRead(@PathVariable("id") Long id,
                             @AuthenticationPrincipal CurrentUser currentUser,
                             @RequestParam(name = "filter", defaultValue = "all") String filter,
                             @RequestParam(name = "page", defaultValue = "0") int page,
                             RedirectAttributes redirectAttributes) {
        try {
            notificationService.markAsRead(id, currentUser.getId());
        } catch (NotificationService.NotificationNotFoundException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        redirectAttributes.addAttribute("filter", filter);
        if (page > 0) {
            redirectAttributes.addAttribute("page", page);
        }
        return "redirect:/notifications";
    }

    @PostMapping("/read-all")
    public String markAllAsRead(@AuthenticationPrincipal CurrentUser currentUser,
                                RedirectAttributes redirectAttributes) {
        notificationService.markAllAsRead(currentUser.getId());
        redirectAttributes.addFlashAttribute("successMessage", "Đã đánh dấu tất cả thông báo là đã đọc.");
        return "redirect:/notifications";
    }
}
