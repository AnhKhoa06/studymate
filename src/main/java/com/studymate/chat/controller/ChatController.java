package com.studymate.chat.controller;

import com.studymate.chat.dto.ChatMessageDto;
import com.studymate.chat.dto.ChatSendRequest;
import com.studymate.chat.service.ChatService;
import com.studymate.common.security.CurrentUser;
import com.studymate.group.dto.GroupDetailDto;
import com.studymate.group.dto.GroupSummaryDto;
import com.studymate.group.service.GroupService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Controller
@RequestMapping("/chat")
@PreAuthorize("hasRole('STUDENT')")
public class ChatController {

    private static final int MESSAGE_PAGE_SIZE = 20;

    private final ChatService chatService;
    private final GroupService groupService;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatController(ChatService chatService,
                          GroupService groupService,
                          SimpMessagingTemplate messagingTemplate) {
        this.chatService = chatService;
        this.groupService = groupService;
        this.messagingTemplate = messagingTemplate;
    }

    @GetMapping
    public String viewChat(@AuthenticationPrincipal CurrentUser currentUser,
                           @RequestParam(name = "groupId", required = false) Long groupId,
                           @RequestParam(name = "page", defaultValue = "0") int page,
                           Model model,
                           RedirectAttributes redirectAttributes) {
        Long userId = currentUser.getId();
        List<GroupSummaryDto> myGroups = groupService.getMyGroups(userId, PageRequest.of(0, 50)).getContent();
        model.addAttribute("myGroups", myGroups);
        model.addAttribute("currentUserId", userId);

        Long activeGroupId = groupId;
        if (activeGroupId == null && !myGroups.isEmpty()) {
            activeGroupId = myGroups.getFirst().id();
        }

        if (activeGroupId != null) {
            try {
                GroupDetailDto activeGroup = groupService.getGroupDetail(activeGroupId, userId);
                Page<ChatMessageDto> historyPage = chatService.getHistory(
                        activeGroupId, userId, PageRequest.of(Math.max(0, page), MESSAGE_PAGE_SIZE));

                // Dao nguoc thu tu trong trang hien tai de tin nhan cu o tren, tin nhan moi o duoi
                List<ChatMessageDto> chronologicalMessages = new ArrayList<>(historyPage.getContent());
                Collections.reverse(chronologicalMessages);

                model.addAttribute("activeGroup", activeGroup);
                model.addAttribute("historyPage", historyPage);
                model.addAttribute("messages", chronologicalMessages);
            } catch (GroupService.GroupNotFoundException ex) {
                redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
                return "redirect:/chat";
            }
        }

        if (!model.containsAttribute("messageForm")) {
            model.addAttribute("messageForm", new ChatSendRequest());
        }
        return "chat/index";
    }

    @PostMapping("/{groupId}/messages")
    public String sendMessageHttp(@PathVariable("groupId") Long groupId,
                                  @AuthenticationPrincipal CurrentUser currentUser,
                                  @Valid @ModelAttribute("messageForm") ChatSendRequest form,
                                  BindingResult bindingResult,
                                  RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            redirectAttributes.addFlashAttribute("errorMessage", "Nội dung tin nhắn không hợp lệ.");
            redirectAttributes.addAttribute("groupId", groupId);
            return "redirect:/chat";
        }
        ChatMessageDto saved = chatService.sendMessage(groupId, currentUser.getId(), form.getContent());
        messagingTemplate.convertAndSend("/topic/groups/" + groupId, saved);
        redirectAttributes.addAttribute("groupId", groupId);
        return "redirect:/chat";
    }
}
